package br.edu.utfpr.td.tsi.projeto_assinador.dto;

public class ValidationResultDTO {
    private boolean signedByUs;

    public ValidationResultDTO(boolean signedByUs) {
        this.signedByUs = signedByUs;
    }

    public boolean isSignedByUs() {
        return signedByUs;
    }
}
