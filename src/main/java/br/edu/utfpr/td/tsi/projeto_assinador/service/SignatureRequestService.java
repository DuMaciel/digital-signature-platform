package br.edu.utfpr.td.tsi.projeto_assinador.service;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.SignerIdentityDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.model.SignatureRequest;

public interface SignatureRequestService {

    SignatureRequest resolveToken(String token);

    void signDocument(String requestId, SignerIdentityDTO signerIdentity,
                      SignatureService.SignaturePlacement placement);

    void rejectSignature(String requestId, String userId, String reason);

    void sendReminder(String requestId, String ownerId);

    byte[] getCurrentPdfForRequest(String requestId);
}
