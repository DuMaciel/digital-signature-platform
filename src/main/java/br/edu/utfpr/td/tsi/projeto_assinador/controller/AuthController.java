package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import br.edu.utfpr.td.tsi.projeto_assinador.model.User;

@Controller
public class AuthController {
	
	@GetMapping("/login")
    public String showLoginPage() {
		return "auth/login";
    }

    @PostMapping("/login")
    public String login(User user) {
    	// TO DO
    	return "signature";
    }

    @GetMapping("/register")
    public String showRegistrationPage(Model model) {
    	model.addAttribute("user", new User());
    	return "auth/register";
    }

    @PostMapping("/register")
    public String register(User user) {
        // TO DO
        return "redirect:/login";
    }
}
