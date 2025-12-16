package br.edu.utfpr.td.tsi.projeto_assinador.dto;

public class ValidationResultDTO {
    private boolean signedByUs;
    private boolean hasOtherSubscriptions;

    public ValidationResultDTO(boolean signedByUs, boolean hasOtherSubscriptions) {
        this.signedByUs = signedByUs;
        this.hasOtherSubscriptions = hasOtherSubscriptions;
    }

    public boolean isSignedByUs() {
        return signedByUs;
    }

    public boolean isHasOtherSubscriptions() {
        return hasOtherSubscriptions;
    }
}
