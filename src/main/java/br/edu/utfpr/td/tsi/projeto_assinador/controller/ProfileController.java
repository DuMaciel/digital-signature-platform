package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.ProfileUpdateDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.dto.UserResponseDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.model.User;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.UserRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.service.UserService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controller for user profile management.
 */
@Slf4j
@Controller
@RequestMapping("/profile")
@RequiredArgsConstructor
public class ProfileController {
    
    private final UserService userService;
    private final UserRepository userRepository;
    
    @GetMapping
    public String showProfile(HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        String userId = (String) session.getAttribute("userId");
        
        if (userId == null) {
            redirectAttributes.addFlashAttribute("error", "Você precisa estar logado para acessar o perfil.");
            return "redirect:/login";
        }
        
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            redirectAttributes.addFlashAttribute("error", "Usuário não encontrado.");
            return "redirect:/login";
        }
        
        if (!model.containsAttribute("profileUpdateDTO")) {
            ProfileUpdateDTO profileDTO = ProfileUpdateDTO.builder()
                .name(user.getName())
                .build();
            model.addAttribute("profileUpdateDTO", profileDTO);
        }
        
        model.addAttribute("user", user);
        model.addAttribute("twoFactorEnabled", user.isTwoFactorEnabled());
        
        log.info("Exibindo perfil para usuário: {}", user.getEmail());
        return "profile";
    }
    
    @PostMapping("/update-name")
    public String updateName(
            @Valid @ModelAttribute("profileUpdateDTO") ProfileUpdateDTO profileUpdateDTO,
            BindingResult bindingResult,
            HttpSession session,
            Model model,
            RedirectAttributes redirectAttributes) {
        
        String userId = (String) session.getAttribute("userId");
        
        if (userId == null) {
            redirectAttributes.addFlashAttribute("error", "Você precisa estar logado.");
            return "redirect:/login";
        }
        
        if (bindingResult.hasErrors()) {
            User user = userRepository.findById(userId).orElse(null);
            model.addAttribute("user", user);
            model.addAttribute("twoFactorEnabled", user != null && user.isTwoFactorEnabled());
            model.addAttribute("error", "Por favor, corrija os erros no formulário");
            return "profile";
        }
        
        try {
            UserResponseDTO updatedUser = userService.updateUserName(userId, profileUpdateDTO.getName());
            
            // Update session
            session.setAttribute("userName", updatedUser.getName());
            session.setAttribute("loggedUser", updatedUser);
            
            log.info("Nome atualizado com sucesso para usuário: {}", userId);
            redirectAttributes.addFlashAttribute("success", "Nome atualizado com sucesso!");
            return "redirect:/profile";
        } catch (Exception e) {
            User user = userRepository.findById(userId).orElse(null);
            model.addAttribute("user", user);
            model.addAttribute("twoFactorEnabled", user != null && user.isTwoFactorEnabled());
            model.addAttribute("error", e.getMessage());
            return "profile";
        }
    }
}
