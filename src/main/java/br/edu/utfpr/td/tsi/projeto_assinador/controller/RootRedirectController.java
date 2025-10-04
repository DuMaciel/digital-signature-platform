package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class RootRedirectController {

    @GetMapping("/")
    public String redirectToLogin() {
        return "redirect:/login";
    }
}