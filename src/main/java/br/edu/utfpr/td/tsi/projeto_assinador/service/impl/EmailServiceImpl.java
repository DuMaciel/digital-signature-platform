package br.edu.utfpr.td.tsi.projeto_assinador.service.impl;

import br.edu.utfpr.td.tsi.projeto_assinador.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Implementation of EmailService.
 * Handles sending emails for verification and notifications.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @Override
    public void sendVerificationEmail(String toEmail, String userName, String verificationToken) {
        try {
            String verificationUrl = baseUrl + "/verify-email?token=" + verificationToken;
            
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(fromEmail);
            message.setTo(toEmail);
            message.setSubject("Verificação de Email - Assinador Digital");
            message.setText(String.format(
                "Olá %s,\n\n" +
                "Obrigado por se registrar no Assinador Digital!\n\n" +
                "Para completar seu cadastro, clique no link abaixo para verificar seu email e definir sua senha:\n\n" +
                "%s\n\n" +
                "Este link expirará em 24 horas.\n\n" +
                "Se você não se cadastrou no Assinador Digital, por favor ignore este email.\n\n" +
                "Atenciosamente,\n" +
                "Equipe Assinador Digital",
                userName, verificationUrl
            ));

            mailSender.send(message);
            log.info("Email de verificação enviado para: {}", toEmail);
        } catch (Exception e) {
            log.error("Erro ao enviar email de verificação para {}: {}", toEmail, e.getMessage());
            throw new RuntimeException("Erro ao enviar email de verificação", e);
        }
    }
}
