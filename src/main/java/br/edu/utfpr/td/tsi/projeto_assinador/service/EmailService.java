package br.edu.utfpr.td.tsi.projeto_assinador.service;

/**
 * Service interface for email operations.
 * Handles sending verification emails and other email notifications.
 */
public interface EmailService {

    /**
     * Send an email verification message to the user.
     * 
     * @param toEmail the recipient email address
     * @param userName the name of the user
     * @param verificationToken the verification token
     */
    void sendVerificationEmail(String toEmail, String userName, String verificationToken);
}
