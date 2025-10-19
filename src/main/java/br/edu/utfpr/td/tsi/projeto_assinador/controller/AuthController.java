package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserLoginDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserRegistrationDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserResponseDTO;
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
    	
    	// Store user in session
    	session.setAttribute("loggedUser", user);
    	session.setAttribute("userId", user.getId());
    	session.setAttribute("userName", user.getName());
    	session.setAttribute("userEmail", user.getEmail());
    	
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
    		"Cadastro realizado com sucesso! Faça login para continuar.");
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
}
