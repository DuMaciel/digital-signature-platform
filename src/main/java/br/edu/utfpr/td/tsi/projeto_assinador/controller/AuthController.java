package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.TwoFactorSetupDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.TwoFactorValidationDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.PasswordSetupDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserLoginDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserRegistrationDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserResponseDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.model.User;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.UserRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.service.UserService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller for user authentication (login and registration).
 * Handles user-facing pages with Thymeleaf templates.
 */
@Controller
@RequiredArgsConstructor
public class AuthController {

	private final UserService userService;
	private final UserRepository userRepository;

	private static final String REDIRECT_LOGIN = "redirect:/login";
	private static final String REDIRECT_HOME = "redirect:/";
	private static final String REDIRECT_PROFILE = "redirect:/profile";
	private static final String VERIFY_EMAIL_VIEW = "auth/verify-email";
	private static final String SETUP_2FA_VIEW = "auth/setup-2fa";
	private static final String VALIDATE_2FA_VIEW = "auth/validate-2fa";

	@GetMapping("/login")
	public String showLoginPage(Model model) {
		if (!model.containsAttribute("loginDTO")) {
			model.addAttribute("loginDTO", new UserLoginDTO());
		}
		return "auth/login";
	}

	@PostMapping("/login")
	public String login(
			@Valid @ModelAttribute("loginDTO") UserLoginDTO loginDTO,
			BindingResult bindingResult,
			HttpSession session,
			Model model) {

		if (bindingResult.hasErrors()) {
			model.addAttribute("error", "Por favor, preencha todos os campos corretamente");
			return "auth/login";
		}

		UserResponseDTO user = userService.authenticateUser(loginDTO);

		// Check if 2FA is enabled
		User userEntity = userRepository.findByEmail(user.getEmail()).orElse(null);
		if (userEntity != null && userEntity.isTwoFactorEnabled()) {
			// Store user ID temporarily for 2FA validation
			session.setAttribute("tempUserId", user.getId());
			return "redirect:/validate-2fa";
		}

		// Login successful (2FA not enabled) - complete session
		setLoginSession(session, user);

		// Check if should show 2FA modal
		if (userEntity != null && !userEntity.isTwoFactorEnabled() && !userEntity.isHideTwoFactorModal()) {
			session.setAttribute("show2FAModal", true);
		}

		return REDIRECT_HOME;
	}

	@GetMapping("/register")
	public String showRegistrationPage(Model model) {
		if (!model.containsAttribute("registrationDTO")) {
			model.addAttribute("registrationDTO", new UserRegistrationDTO());
		}
		return "auth/register";
	}

	@PostMapping("/register")
	public String register(
			@Valid @ModelAttribute("registrationDTO") UserRegistrationDTO registrationDTO,
			BindingResult bindingResult,
			RedirectAttributes redirectAttributes,
			Model model) {

		if (bindingResult.hasErrors()) {
			model.addAttribute("error", "Por favor, corrija os erros no formulário");
			return "auth/register";
		}

		userService.registerUser(registrationDTO);
		redirectAttributes.addFlashAttribute("success",
				"Cadastro realizado! Verifique seu email para confirmar sua conta e definir sua senha.");
		return REDIRECT_LOGIN;
	}

	@GetMapping("/logout")
	public String logout(HttpSession session, RedirectAttributes redirectAttributes) {
		session.invalidate();

		redirectAttributes.addFlashAttribute("success", "Logout realizado com sucesso!");
		return REDIRECT_LOGIN;
	}

	@GetMapping("/verify-email")
	public String verifyEmail(@RequestParam("token") String token, Model model) {
		populateVerifyEmailModel(token, model);
		return VERIFY_EMAIL_VIEW;
	}

	@PostMapping("/verify-email")
	public String setPasswordAndVerify(
			@RequestParam("token") String token,
			@Valid @ModelAttribute("passwordSetupDTO") PasswordSetupDTO passwordSetupDTO,
			BindingResult bindingResult,
			HttpSession session,
			Model model,
			RedirectAttributes redirectAttributes) {
		if (bindingResult.hasErrors()) {
			if (populateVerifyEmailModel(token, model)) {
				model.addAttribute("error", "Por favor, corrija os erros no formulário");
			}
			return VERIFY_EMAIL_VIEW;
		}

		if (!passwordSetupDTO.getPassword().equals(passwordSetupDTO.getConfirmPassword())) {
			if (populateVerifyEmailModel(token, model)) {
				model.addAttribute("error", "As senhas não coincidem");
			}
			return VERIFY_EMAIL_VIEW;
		}

		try {
			UserResponseDTO user = userService.setPasswordAndVerifyEmail(token, passwordSetupDTO.getPassword());
			setLoginSession(session, user);
			session.setAttribute("show2FAModal", true);

			redirectAttributes.addFlashAttribute("success",
					"Email verificado com sucesso! Você está agora logado.");
			return REDIRECT_HOME;
		} catch (Exception e) {
			if (populateVerifyEmailModel(token, model)) {
				model.addAttribute("passwordSetupDTO", new PasswordSetupDTO());
				model.addAttribute("error", e.getMessage());
			}
			return VERIFY_EMAIL_VIEW;
		}
	}

	@GetMapping("/setup-2fa")
	public String showSetup2FA(HttpSession session, Model model, RedirectAttributes redirectAttributes) {
		User user = resolveLoggedUser(session, redirectAttributes,
				"Você precisa estar logado para configurar 2FA.");
		if (user == null) {
			return REDIRECT_LOGIN;
		}

		if (user.isTwoFactorEnabled()) {
			redirectAttributes.addFlashAttribute("info", "2FA já está configurado para esta conta.");
			return REDIRECT_HOME;
		}

		return renderSetup2faForm(user, model);
	}

	@PostMapping("/setup-2fa")
	public String setup2FA(
			@Valid @ModelAttribute("validationDTO") TwoFactorValidationDTO validationDTO,
			BindingResult bindingResult,
			HttpSession session,
			Model model,
			RedirectAttributes redirectAttributes) {

		User user = resolveLoggedUser(session, redirectAttributes,
				"Você precisa estar logado para configurar 2FA.");
		if (user == null) {
			return REDIRECT_LOGIN;
		}

		if (bindingResult.hasErrors()) {
			model.addAttribute("error", "Por favor, insira um código válido de 6 dígitos");
			return renderSetup2faForm(user, model);
		}

		try {
			userService.enable2FA(user.getId(), Integer.parseInt(validationDTO.getCode()));
			session.removeAttribute("show2FAModal");

			redirectAttributes.addFlashAttribute("success", "Autenticação de dois fatores configurada com sucesso!");
			return REDIRECT_HOME;
		} catch (Exception e) {
			model.addAttribute("error", e.getMessage());
			return renderSetup2faForm(user, model);
		}
	}

	@PostMapping("/disable-2fa")
	public String disable2FA(HttpSession session, RedirectAttributes redirectAttributes) {
		User user = resolveLoggedUser(session, redirectAttributes, "Você precisa estar logado.");
		if (user == null) {
			return REDIRECT_LOGIN;
		}

		try {
			userService.disable2FA(user.getId());
			userService.setHideTwoFactorModal(user.getId(), false);
			redirectAttributes.addFlashAttribute("success", "Autenticação de dois fatores desabilitada com sucesso!");
			return REDIRECT_PROFILE;
		} catch (Exception e) {
			redirectAttributes.addFlashAttribute("error", e.getMessage());
			return REDIRECT_PROFILE;
		}
	}

	@PostMapping("/hide-2fa-modal")
	public String hide2FAModal(
			@RequestParam(value = "hidePermanently", required = false, defaultValue = "false") boolean hidePermanently,
			HttpSession session,
			RedirectAttributes redirectAttributes) {
		User user = resolveLoggedUser(session, redirectAttributes, "Você precisa estar logado.");
		if (user == null) {
			return REDIRECT_LOGIN;
		}

		// Always remove from session (marks as shown in this session)
		session.removeAttribute("show2FAModal");

		// If user wants to hide permanently, update database
		if (hidePermanently) {
			try {
				userService.setHideTwoFactorModal(user.getId(), true);
			} catch (Exception ignored) {
			}
		}

		return REDIRECT_HOME;
	}

	@GetMapping("/validate-2fa")
	public String showValidate2FA(HttpSession session, Model model, RedirectAttributes redirectAttributes) {
		User user = resolveTempUser(session, redirectAttributes);
		if (user == null) {
			return REDIRECT_LOGIN;
		}

		return renderValidate2faForm(user, model);
	}

	@PostMapping("/validate-2fa")
	public String validate2FA(
			@Valid @ModelAttribute("validationDTO") TwoFactorValidationDTO validationDTO,
			BindingResult bindingResult,
			HttpSession session,
			Model model,
			RedirectAttributes redirectAttributes) {

		User user = resolveTempUser(session, redirectAttributes);
		if (user == null) {
			return REDIRECT_LOGIN;
		}

		if (bindingResult.hasErrors()) {
			model.addAttribute("error", "Por favor, insira um código válido de 6 dígitos");
			apply2faValidationContext(model, user);
			return VALIDATE_2FA_VIEW;
		}

		boolean isValid = userService.validate2FA(user.getId(), Integer.parseInt(validationDTO.getCode()));

		if (!isValid) {
			model.addAttribute("error", "Código inválido. Por favor, tente novamente.");
			apply2faValidationContext(model, user);
			model.addAttribute("userEmail", user.getEmail());
			model.addAttribute("validationDTO", new TwoFactorValidationDTO());
			return VALIDATE_2FA_VIEW;
		}

		// Complete login: set full session
		UserResponseDTO userDTO = UserResponseDTO.builder()
				.id(user.getId())
				.name(user.getName())
				.email(user.getEmail())
				.createdAt(user.getCreatedAt())
				.updatedAt(user.getUpdatedAt())
				.build();

		session.removeAttribute("tempUserId");
		setLoginSession(session, userDTO);

		return REDIRECT_HOME;
	}

	private boolean populateVerifyEmailModel(String token, Model model) {
		try {
			UserResponseDTO user = userService.verifyEmailToken(token);
			model.addAttribute("token", token);
			model.addAttribute("userEmail", user.getEmail());
			model.addAttribute("userName", user.getName());
			if (!model.containsAttribute("passwordSetupDTO")) {
				model.addAttribute("passwordSetupDTO", new PasswordSetupDTO());
			}
			System.out.println("model populated for verify email with user: " + model);
			return true;
		} catch (Exception e) {
			System.out.println("Error populating verify email model: " + e.getMessage());
			model.addAttribute("success", false);
			model.addAttribute("error", e.getMessage());
			return false;
		}
	}

	private void setLoginSession(HttpSession session, UserResponseDTO user) {
		session.setAttribute("loggedUser", user);
		session.setAttribute("userId", user.getId());
		session.setAttribute("userName", user.getName());
		session.setAttribute("userEmail", user.getEmail());
	}

	private User resolveLoggedUser(HttpSession session, RedirectAttributes redirectAttributes, String message) {
		return getSessionAttribute(session, "userId", message, redirectAttributes)
				.flatMap(id -> findUser(id, redirectAttributes))
				.orElse(null);
	}

	private User resolveTempUser(HttpSession session, RedirectAttributes redirectAttributes) {
		return getSessionAttribute(session, "tempUserId", "Usuário não encontrado.", redirectAttributes)
				.flatMap(id -> findUser(id, redirectAttributes))
				.orElse(null);
	}

	private Optional<String> getSessionAttribute(HttpSession session, String attributeName, String errorMessage,
			RedirectAttributes redirectAttributes) {
		String value = (String) session.getAttribute(attributeName);
		if (value == null) {
			redirectAttributes.addFlashAttribute("error", errorMessage);
		}
		return Optional.ofNullable(value);
	}

	private Optional<User> findUser(String userId, RedirectAttributes redirectAttributes) {
		Optional<User> userOpt = userRepository.findById(userId);
		if (userOpt.isEmpty()) {
			redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
		}
		return userOpt;
	}

	private String renderSetup2faForm(User user, Model model) {
		TwoFactorSetupDTO setupDTO = userService.generate2FASecret(user.getId());
		model.addAttribute("qrCode", setupDTO.getQrCodeBase64());
		model.addAttribute("secret", setupDTO.getManualEntryKey());
		model.addAttribute("userName", user.getName());
		model.addAttribute("validationDTO", new TwoFactorValidationDTO());
		return SETUP_2FA_VIEW;
	}

	private String renderValidate2faForm(User user, Model model) {
		apply2faValidationContext(model, user);
		model.addAttribute("validationDTO", new TwoFactorValidationDTO());
		return VALIDATE_2FA_VIEW;
	}

	private void apply2faValidationContext(Model model, User user) {
		model.addAttribute("userId", user.getId());
		model.addAttribute("userName", user.getName());
	}
}
