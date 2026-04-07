package br.edu.utfpr.td.tsi.projeto_assinador.controller;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.SignerIdentityDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.model.SignatureAuditLog;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.SignatureAuditLogRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.service.SignatureService;
import br.edu.utfpr.td.tsi.projeto_assinador.util.CpfValidator;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;

@Controller
public class SignatureController {

    @Autowired
    private SignatureService signatureService;

    @Autowired
    private SignatureAuditLogRepository auditLogRepository;

    @Value("${app.base-url:}")
    private String appBaseURL;

    private final File outputFile = new File("pdf-assinado.pdf");
    private static final String PENDING_PDF_KEY = "pendingPdf";
    private static final String PENDING_NAME_KEY = "pendingPdfName";

    @GetMapping("/")
    public String index() {
        return "redirect:/documents";
    }

    @GetMapping("/sign-pdf")
    public String signPdfPage() {
        return "index";
    }

    @PostMapping("/preview")
    public String previewPdf(@RequestParam("arquivo") MultipartFile file, HttpSession session, Model model) {
        if (file.isEmpty()) {
            model.addAttribute("error", "Selecione um arquivo PDF para continuar.");
            return "index";
        }

        try {
            session.setAttribute(PENDING_PDF_KEY, file.getBytes());
            session.setAttribute(PENDING_NAME_KEY, file.getOriginalFilename());
            model.addAttribute("fileName", file.getOriginalFilename());
            model.addAttribute("userName", session.getAttribute("userName"));
            model.addAttribute("userEmail", session.getAttribute("userEmail"));
            model.addAttribute("cpfMasked", CpfValidator.mask((String) session.getAttribute("userCpf")));
            model.addAttribute("signDateTime", java.time.format.DateTimeFormatter
                    .ofPattern("dd/MM/yyyy HH:mm:ss").format(java.time.LocalDateTime.now()));
            model.addAttribute("documentHash", "");
            model.addAttribute("validatorURL", appBaseURL + "/validator");
            return "signature-preview";
        } catch (IOException e) {
            model.addAttribute("error", "Não foi possível preparar o PDF: " + e.getMessage());
            return "index";
        }
    }

    @GetMapping("/preview/pdf")
    public ResponseEntity<ByteArrayResource> previewPdfContent(HttpSession session) {
        byte[] pdfBytes = (byte[]) session.getAttribute(PENDING_PDF_KEY);
        if (pdfBytes == null || pdfBytes.length == 0) {
            return ResponseEntity.notFound().build();
        }

        ByteArrayResource resource = new ByteArrayResource(pdfBytes);
        return ResponseEntity.ok()
                .contentLength(pdfBytes.length)
                .contentType(MediaType.APPLICATION_PDF)
                .body(resource);
    }

    @PostMapping("/assinar")
    public String signPdf(@RequestParam("stampX") double stampX,
                          @RequestParam("stampYFromBottom") double stampYFromBottom,
                          @RequestParam("pageNumber") int pageNumber,
                          HttpSession session,
                          HttpServletRequest request,
                          Model model) {

        byte[] pendingPdf = (byte[]) session.getAttribute(PENDING_PDF_KEY);
        if (pendingPdf == null || pendingPdf.length == 0) {
            model.addAttribute("error", "Nenhum PDF aguardando assinatura. Por favor, envie o arquivo novamente.");
            return "index";
        }

        try (FileOutputStream output = new FileOutputStream(outputFile)) {

            String userName = requireSessionAttribute(session, "userName");
            String userEmail = requireSessionAttribute(session, "userEmail");
            String userCpf = (String) session.getAttribute("userCpf");

            if (userCpf == null || userCpf.isBlank()) {
                model.addAttribute("error",
                        "É necessário cadastrar seu CPF no perfil antes de assinar documentos.");
                return "redirect:/profile";
            }

            SignerIdentityDTO signerIdentity = SignerIdentityDTO.builder()
                    .fullName(userName)
                    .email(userEmail)
                    .cpf(userCpf.replaceAll("[^0-9]", ""))
                    .build();

            int normalizedPage = Math.max(pageNumber, 1);
            SignatureService.SignaturePlacement placement = new SignatureService.SignaturePlacement(
                    normalizedPage - 1,
                    stampX,
                    stampYFromBottom
            );

            signatureService.signPDF(pendingPdf, output, signerIdentity, placement);
            model.addAttribute("pdfSigned", true);

            // Record audit log
            try {
                java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
                String docHash = bytesToHex(md.digest(pendingPdf));
                byte[] signedBytes = java.nio.file.Files.readAllBytes(outputFile.toPath());
                String signedHash = bytesToHex(md.digest(signedBytes));
                String cpfHash = bytesToHex(md.digest(signerIdentity.getCpf().getBytes()));

                auditLogRepository.save(SignatureAuditLog.builder()
                        .userId((String) session.getAttribute("userId"))
                        .signerName(signerIdentity.getFullName())
                        .signerCpfHash(cpfHash)
                        .signerEmail(signerIdentity.getEmail())
                        .documentHashSha256(docHash)
                        .signedDocumentHashSha256(signedHash)
                        .signedAt(java.time.LocalDateTime.now())
                        .ipAddress(request.getRemoteAddr())
                        .signatureReason("Assinatura eletrônica avançada - Lei 14.063/2020")
                        .build());
            } catch (Exception auditEx) {
                System.err.println("Erro ao registrar auditoria: " + auditEx.getMessage());
            }

            session.removeAttribute(PENDING_PDF_KEY);
            session.removeAttribute(PENDING_NAME_KEY);
        } catch (IllegalStateException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("fileName", session.getAttribute(PENDING_NAME_KEY));
            model.addAttribute("userName", session.getAttribute("userName"));
            model.addAttribute("userEmail", session.getAttribute("userEmail"));
            return "signature-preview";
        } catch (Exception e) {
            model.addAttribute("error", "Erro ao assinar o PDF: " + e.getMessage());
            model.addAttribute("fileName", session.getAttribute(PENDING_NAME_KEY));
            model.addAttribute("userName", session.getAttribute("userName"));
            model.addAttribute("userEmail", session.getAttribute("userEmail"));
            return "signature-preview";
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

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private String requireSessionAttribute(HttpSession session, String attributeName) {
        Object value = session.getAttribute(attributeName);
        if (Objects.isNull(value)) {
            throw new IllegalStateException("Sessão inválida. Faça login novamente.");
        }
        return value.toString();
    }
}
