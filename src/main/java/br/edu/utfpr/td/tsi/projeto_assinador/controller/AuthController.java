package br.edu.utfpr.td.tsi.projeto_assinador.controller;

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
import lombok.extern.slf4j.Slf4j;

/**
 * Controller for user authentication (login and registration).
 * Handles user-facing pages with Thymeleaf templates.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class AuthController {
	
	private final UserService userService;
	private final UserRepository userRepository;
	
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
    	
    	log.info("Tentativa de login para email: {}", loginDTO.getEmail());
    	UserResponseDTO user = userService.authenticateUser(loginDTO);
    	
    	// Check if 2FA is enabled
    	User userEntity = userRepository.findByEmail(user.getEmail()).orElse(null);
    	if (userEntity != null && userEntity.isTwoFactorEnabled()) {
    		// Store user ID temporarily for 2FA validation
    		session.setAttribute("tempUserId", user.getId());
    		log.info("2FA requerido para usuário: {}", user.getEmail());
    		return "redirect:/validate-2fa";
    	}
    	
    	// Login successful (2FA not enabled) - complete session
    	session.setAttribute("loggedUser", user);
    	session.setAttribute("userId", user.getId());
    	session.setAttribute("userName", user.getName());
    	session.setAttribute("userEmail", user.getEmail());
    	
    	// Check if should show 2FA modal
    	if (userEntity != null && !userEntity.isTwoFactorEnabled() && !userEntity.isHideTwoFactorModal()) {
    		session.setAttribute("show2FAModal", true);
    	}
    	
    	log.info("Login bem-sucedido para usuário: {}", user.getEmail());
    	return "redirect:/";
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
    	
    	log.info("Tentativa de registro para email: {}", registrationDTO.getEmail());
    	UserResponseDTO user = userService.registerUser(registrationDTO);
    	
    	log.info("Registro bem-sucedido para usuário: {}", user.getEmail());
    	redirectAttributes.addFlashAttribute("success", 
    		"Cadastro realizado! Verifique seu email para confirmar sua conta e definir sua senha.");
    	return "redirect:/login";
    }
    
    @GetMapping("/logout")
    public String logout(HttpSession session, RedirectAttributes redirectAttributes) {
    	String userName = (String) session.getAttribute("userName");
    	session.invalidate();
    	
    	log.info("Usuário desconectado: {}", userName);
    	redirectAttributes.addFlashAttribute("success", "Logout realizado com sucesso!");
    	return "redirect:/login";
    }
    
    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam("token") String token, Model model) {
    	log.info("Acessando página de verificação de email com token");
    	
    	try {
    		UserResponseDTO user = userService.verifyEmailToken(token);
    		model.addAttribute("token", token);
    		model.addAttribute("userEmail", user.getEmail());
    		model.addAttribute("userName", user.getName());
    		model.addAttribute("passwordSetupDTO", new PasswordSetupDTO());
    		log.info("Token válido, exibindo formulário de senha para: {}", user.getEmail());
    		return "auth/verify-email";
    	} catch (Exception e) {
    		model.addAttribute("success", false);
    		model.addAttribute("error", e.getMessage());
    		log.error("Erro na verificação de email: {}", e.getMessage());
    		return "auth/verify-email";
    	}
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
    		try {
    			UserResponseDTO user = userService.verifyEmailToken(token);
    			model.addAttribute("token", token);
    			model.addAttribute("userEmail", user.getEmail());
    			model.addAttribute("userName", user.getName());
    			model.addAttribute("error", "Por favor, corrija os erros no formulário");
    			return "auth/verify-email";
    		} catch (Exception e) {
    			model.addAttribute("success", false);
    			model.addAttribute("error", e.getMessage());
    			return "auth/verify-email";
    		}
    	}
    	
    	// Check if passwords match
    	if (!passwordSetupDTO.getPassword().equals(passwordSetupDTO.getConfirmPassword())) {
    		try {
    			UserResponseDTO user = userService.verifyEmailToken(token);
    			model.addAttribute("token", token);
    			model.addAttribute("userEmail", user.getEmail());
    			model.addAttribute("userName", user.getName());
    			model.addAttribute("error", "As senhas não coincidem");
    			model.addAttribute("passwordSetupDTO", new PasswordSetupDTO());
    			return "auth/verify-email";
    		} catch (Exception e) {
    			model.addAttribute("success", false);
    			model.addAttribute("error", e.getMessage());
    			return "auth/verify-email";
    		}
    	}
    	
    	try {
    		// Set password and verify email
    		UserResponseDTO user = userService.setPasswordAndVerifyEmail(token, passwordSetupDTO.getPassword());
    		
    		// Auto-login: Set full session immediately after password setup
    		session.setAttribute("loggedUser", user);
    		session.setAttribute("userId", user.getId());
    		session.setAttribute("userName", user.getName());
			session.setAttribute("show2FAModal", true);
    		
    		log.info("Senha definida e usuário logado automaticamente: {}", user.getEmail());
    		redirectAttributes.addFlashAttribute("success", 
    			"Email verificado com sucesso! Você está agora logado.");
    		return "redirect:/";
    	} catch (Exception e) {
    		try {
    			UserResponseDTO user = userService.verifyEmailToken(token);
    			model.addAttribute("token", token);
    			model.addAttribute("userEmail", user.getEmail());
    			model.addAttribute("userName", user.getName());
    			model.addAttribute("error", e.getMessage());
    			model.addAttribute("passwordSetupDTO", new PasswordSetupDTO());
    			return "auth/verify-email";
    		} catch (Exception ex) {
    			model.addAttribute("success", false);
    			model.addAttribute("error", ex.getMessage());
    			return "auth/verify-email";
    		}
    	}
    }
    
    @GetMapping("/setup-2fa")
    public String showSetup2FA(HttpSession session, Model model, RedirectAttributes redirectAttributes) {
    	// Check if user is logged in
    	String userId = (String) session.getAttribute("userId");
    	
    	if (userId == null) {
    		redirectAttributes.addFlashAttribute("error", "Você precisa estar logado para configurar 2FA.");
    		return "redirect:/login";
    	}
    	
    	// Check if 2FA is already enabled
    	User userEntity = userRepository.findById(userId).orElse(null);
    	if (userEntity == null) {
    		redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
    		return "redirect:/login";
    	}
    	
    	if (userEntity.isTwoFactorEnabled()) {
    		redirectAttributes.addFlashAttribute("info", "2FA já está configurado para esta conta.");
    		return "redirect:/";
    	}
    	
    	// Generate 2FA secret and QR code
    	TwoFactorSetupDTO setupDTO = userService.generate2FASecret(userId);
    	model.addAttribute("qrCode", setupDTO.getQrCodeBase64());
    	model.addAttribute("secret", setupDTO.getManualEntryKey());
    	model.addAttribute("userName", userEntity.getName());
    	model.addAttribute("validationDTO", new TwoFactorValidationDTO());
    	
    	log.info("Exibindo página de configuração 2FA (opcional) para: {}", userEntity.getEmail());
    	return "auth/setup-2fa";
    }
    
    @PostMapping("/setup-2fa")
    public String setup2FA(
    		@Valid @ModelAttribute("validationDTO") TwoFactorValidationDTO validationDTO,
    		BindingResult bindingResult,
    		HttpSession session,
    		Model model,
    		RedirectAttributes redirectAttributes) {
    	
    	String userId = (String) session.getAttribute("userId");
    	
    	if (userId == null) {
    		redirectAttributes.addFlashAttribute("error", "Você precisa estar logado para configurar 2FA.");
    		return "redirect:/login";
    	}
    	
    	// Get user from database
    	User userEntity = userRepository.findById(userId).orElse(null);
    	if (userEntity == null) {
    		redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
    		return "redirect:/login";
    	}
    	
    	if (bindingResult.hasErrors()) {
    		model.addAttribute("error", "Por favor, insira um código válido de 6 dígitos");
    		// Regenerate QR code for display
    		TwoFactorSetupDTO setupDTO = userService.generate2FASecret(userId);
    		model.addAttribute("qrCode", setupDTO.getQrCodeBase64());
    		model.addAttribute("secret", setupDTO.getManualEntryKey());
    		model.addAttribute("userName", userEntity.getName());
    		return "auth/setup-2fa";
    	}
    	
    	try {
    		UserResponseDTO user = userService.enable2FA(userId, validationDTO.getCode());
    		
    		log.info("2FA configurado com sucesso para: {}", user.getEmail());
    		redirectAttributes.addFlashAttribute("success", "Autenticação de dois fatores configurada com sucesso!");
    		return "redirect:/";
    	} catch (Exception e) {
    		model.addAttribute("error", e.getMessage());
    		// Regenerate QR code for display
    		TwoFactorSetupDTO setupDTO = userService.generate2FASecret(userId);
    		model.addAttribute("qrCode", setupDTO.getQrCodeBase64());
    		model.addAttribute("secret", setupDTO.getManualEntryKey());
    		model.addAttribute("userName", userEntity.getName());
    		return "auth/setup-2fa";
    	}
    }

	@PostMapping("/disable-2fa")
    public String disable2FA(HttpSession session, RedirectAttributes redirectAttributes) {
        String userId = (String) session.getAttribute("userId");
        
        if (userId == null) {
            redirectAttributes.addFlashAttribute("error", "Você precisa estar logado.");
            return "redirect:/login";
        }
        
        try {
            userService.disable2FA(userId);
            userService.setHideTwoFactorModal(userId, false);
            log.info("2FA desabilitado para usuário: {}", userId);
            redirectAttributes.addFlashAttribute("success", "Autenticação de dois fatores desabilitada com sucesso!");
            return "redirect:/profile";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/profile";
        }
    }
    
    @PostMapping("/hide-2fa-modal")
    public String hide2FAModal(
    		@RequestParam(value = "hidePermanently", required = false, defaultValue = "false") boolean hidePermanently,
    		HttpSession session, 
    		RedirectAttributes redirectAttributes) {
    	String userId = (String) session.getAttribute("userId");
    	
    	if (userId == null) {
    		redirectAttributes.addFlashAttribute("error", "Você precisa estar logado.");
    		return "redirect:/login";
    	}
    	
    	// Always remove from session (marks as shown in this session)
    	session.removeAttribute("show2FAModal");
    	
    	// If user wants to hide permanently, update database
    	if (hidePermanently) {
    		try {
    			userService.setHideTwoFactorModal(userId, true);
    			log.info("Usuário optou por não ver mais o modal 2FA permanentemente: {}", userId);
    		} catch (Exception e) {
    			log.error("Erro ao definir preferência permanente de modal 2FA: {}", e.getMessage());
    		}
    	} else {
    		log.info("Modal 2FA marcado como visualizado para esta sessão: {}", userId);
    	}
    	
    	return "redirect:/";
    }
    
    @GetMapping("/validate-2fa")
    public String showValidate2FA(HttpSession session, Model model, RedirectAttributes redirectAttributes) {
		String userId = session.getAttribute("tempUserId") != null ? (String) session.getAttribute("tempUserId") : null;
		if (userId == null) {
			redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
			return "redirect:/login";
		}

    	User user = userRepository.findById(userId).orElse(null);
    	
    	if (user == null) {
    		redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
    		return "redirect:/login";
    	}
    	
    	model.addAttribute("userId", userId);
    	model.addAttribute("userName", user.getName());
    	model.addAttribute("validationDTO", new TwoFactorValidationDTO());
    	
    	log.info("Exibindo página de validação 2FA para: {}", user.getEmail());
    	return "auth/validate-2fa";
    }
    
    @PostMapping("/validate-2fa")
    public String validate2FA(
    		@Valid @ModelAttribute("validationDTO") TwoFactorValidationDTO validationDTO,
    		BindingResult bindingResult,
    		HttpSession session,
    		Model model,
    		RedirectAttributes redirectAttributes) {

		String userId = session.getAttribute("tempUserId") != null ? (String) session.getAttribute("tempUserId") : null;
		if (userId == null) {
			redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
			return "redirect:/login";
		}
    	
    	User user = userRepository.findById(userId).orElse(null);
    	
    	if (user == null) {
    		redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
    		return "redirect:/login";
    	}
    	
    	if (bindingResult.hasErrors()) {
    		model.addAttribute("error", "Por favor, insira um código válido de 6 dígitos");
    		model.addAttribute("userId", userId);
    		model.addAttribute("userName", user.getName());
    		return "auth/validate-2fa";
    	}
    	
    	boolean isValid = userService.validate2FA(userId, validationDTO.getCode());
    	
    	if (!isValid) {
    		model.addAttribute("error", "Código inválido. Por favor, tente novamente.");
    		model.addAttribute("userId", userId);
    		model.addAttribute("userName", user.getName());
    		model.addAttribute("userEmail", user.getEmail());
    		model.addAttribute("validationDTO", new TwoFactorValidationDTO());
    		log.warn("Código 2FA inválido para: {}", user.getEmail());
    		return "auth/validate-2fa";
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
    	session.setAttribute("loggedUser", userDTO);
    	session.setAttribute("userId", user.getId());
    	session.setAttribute("userName", user.getName());
		session.setAttribute("userEmail", user.getEmail());
    	
    	log.info("2FA validado com sucesso para: {}", user.getEmail());
    	return "redirect:/";
    }
}
