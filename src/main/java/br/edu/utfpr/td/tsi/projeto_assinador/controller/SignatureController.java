package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import br.edu.utfpr.td.tsi.projeto_assinador.service.SignatureService;
import jakarta.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;

@Controller
public class SignatureController {

    @Autowired
    private SignatureService signatureService;

    private final File outputFile = new File("pdf-assinado.pdf");

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @PostMapping("/assinar")
    public String signPdf(@RequestParam("arquivo") MultipartFile file, HttpSession session, Model model) {
        try {
            String userName = session.getAttribute("userName").toString();
            String userEmail = session.getAttribute("userEmail").toString();
            signatureService.signPDF(file.getInputStream(), new FileOutputStream(outputFile), userName, userEmail);
            model.addAttribute("pdfSigned", true);
        } catch (Exception e) {
            model.addAttribute("error", "Erro ao assinar o PDF: " + e.getMessage());
        }
        return "index";
    }

    @GetMapping("/pdf-assinado")
    public ResponseEntity<InputStreamResource> downloadPdf() throws IOException {
        InputStreamResource resource = new InputStreamResource(new FileInputStream(outputFile));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"pdf-assinado.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(resource);
    }
}
