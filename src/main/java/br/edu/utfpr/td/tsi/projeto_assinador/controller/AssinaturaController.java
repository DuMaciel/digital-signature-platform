package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import br.edu.utfpr.td.tsi.projeto_assinador.service.AssinaturaService;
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
public class AssinaturaController {

    @Autowired
    private AssinaturaService assinaturaService;

    private final File outputFile = new File("pdf-assinado.pdf");

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @PostMapping("/assinar")
    public String assinar(@RequestParam("arquivo") MultipartFile file, Model model) {
        try {
            assinaturaService.assinarPDF(file.getInputStream(), new FileOutputStream(outputFile));
            model.addAttribute("pdfAssinado", true);
        } catch (Exception e) {
            model.addAttribute("erro", "Erro ao assinar o PDF: " + e.getMessage());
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
