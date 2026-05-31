package br.edu.utfpr.td.tsi.projeto_assinador.service.impl;

import br.edu.utfpr.td.tsi.projeto_assinador.dto.SignerIdentityDTO;
import br.edu.utfpr.td.tsi.projeto_assinador.model.SignatureDocument;
import br.edu.utfpr.td.tsi.projeto_assinador.model.SignatureRequest;
import br.edu.utfpr.td.tsi.projeto_assinador.model.enums.DocumentStatus;
import br.edu.utfpr.td.tsi.projeto_assinador.model.enums.SignatureRequestStatus;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.SignatureDocumentRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.SignatureRequestRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.service.EmailService;
import br.edu.utfpr.td.tsi.projeto_assinador.service.SignatureRequestService;
import br.edu.utfpr.td.tsi.projeto_assinador.service.SignatureService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SignatureRequestServiceImpl implements SignatureRequestService {

    private final SignatureRequestRepository requestRepository;
    private final SignatureDocumentRepository documentRepository;
    private final SignatureService signatureService;
    private final EmailService emailService;
    private final GridFsTemplate gridFsTemplate;
    private final DocumentServiceImpl documentServiceImpl;

    private static final int MAX_RETRIES = 3;

    @Override
    public SignatureRequest resolveToken(String token) {
        return requestRepository.findByToken(token)
                .orElseThrow(() -> new RuntimeException("Token de assinatura inválido ou expirado"));
    }

    @Override
    public void signDocument(String requestId, SignerIdentityDTO signerIdentity,
                             SignatureService.SignaturePlacement placement) {
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                doSign(requestId, signerIdentity, placement);
                return;
            } catch (OptimisticLockingFailureException e) {
                log.warn("Conflito de concorrência (tentativa {}/{}) ao assinar documento", attempt, MAX_RETRIES);
                if (attempt == MAX_RETRIES) {
                    throw new RuntimeException("O documento está sendo assinado por outra pessoa. Tente novamente em instantes.", e);
                }
            }
        }
    }

    private void doSign(String requestId, SignerIdentityDTO signerIdentity,
                        SignatureService.SignaturePlacement placement) {
        SignatureRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Solicitação de assinatura não encontrada"));

        if (request.getStatus() != SignatureRequestStatus.PENDING) {
            throw new RuntimeException("Esta solicitação de assinatura não está pendente");
        }

        SignatureDocument document = documentRepository.findById(request.getDocumentId())
                .orElseThrow(() -> new RuntimeException("Documento não encontrado"));

        if (document.getStatus() != DocumentStatus.PENDING) {
            throw new RuntimeException("Este documento não está mais disponível para assinatura");
        }

        try {
            // Load current PDF from GridFS
            byte[] currentPdf = documentServiceImpl.loadFromGridFs(document.getCurrentFileId());

            // Sign the PDF
            ByteArrayOutputStream signedOutput = new ByteArrayOutputStream();
            signatureService.signPDF(currentPdf, signedOutput, signerIdentity, placement);
            byte[] signedPdf = signedOutput.toByteArray();

            // Store signed PDF in GridFS
            ObjectId newFileId = gridFsTemplate.store(
                    new ByteArrayInputStream(signedPdf),
                    document.getTitle() + "_signed",
                    "application/pdf"
            );

            // Excluir versão intermediária anterior (preservar apenas o original)
            String prevFileId = document.getCurrentFileId();
            if (prevFileId != null && !prevFileId.equals(document.getOriginalFileId())) {
                gridFsTemplate.delete(new Query(Criteria.where("_id").is(new ObjectId(prevFileId))));
            }

            // Update document with new file (optimistic locking protects this)
            document.setCurrentFileId(newFileId.toString());
            document.updateTimestamp();

            // Update request status
            request.setStatus(SignatureRequestStatus.SIGNED);
            request.setSignerUserId(signerIdentity.getCpf());
            request.setSignedAt(LocalDateTime.now());
            request.updateTimestamp();
            requestRepository.save(request);

            // Check completion
            long signedCount = requestRepository.countByDocumentIdAndStatus(document.getId(), SignatureRequestStatus.SIGNED);

            if (signedCount >= document.getTotalSigners()) {
                document.setStatus(DocumentStatus.COMPLETED);
                documentRepository.save(document);
                notifyCompletion(document);
            } else {
                documentRepository.save(document);
                emailService.sendSignatureProgress(
                        document.getOwnerEmail(),
                        document.getOwnerName(),
                        document.getTitle(),
                        (int) signedCount,
                        document.getTotalSigners()
                );
            }

            log.info("Documento {} assinado por {}", document.getId(), signerIdentity.getEmail());

        } catch (OptimisticLockingFailureException e) {
            throw e;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("Erro ao assinar documento: {}", e.getMessage());
            throw new RuntimeException("Erro ao processar a assinatura", e);
        }
    }

    @Override
    public void rejectSignature(String requestId, String userId, String reason) {
        SignatureRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Solicitação não encontrada"));

        if (request.getStatus() != SignatureRequestStatus.PENDING) {
            throw new RuntimeException("Esta solicitação não está pendente");
        }

        request.setStatus(SignatureRequestStatus.REJECTED);
        request.setRejectionReason(reason);
        request.updateTimestamp();
        requestRepository.save(request);

        // Notify owner
        SignatureDocument document = documentRepository.findById(request.getDocumentId()).orElse(null);
        if (document != null) {
            emailService.sendSignatureRejected(
                    document.getOwnerEmail(),
                    document.getOwnerName(),
                    document.getTitle(),
                    request.getSignerName(),
                    reason
            );
        }

        log.info("Assinatura rejeitada para request {} por motivo: {}", requestId, reason);
    }

    @Override
    public void sendReminder(String requestId, String ownerId) {
        SignatureRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Solicitação não encontrada"));

        SignatureDocument document = documentRepository.findById(request.getDocumentId())
                .orElseThrow(() -> new RuntimeException("Documento não encontrado"));

        if (!document.getOwnerId().equals(ownerId)) {
            throw new RuntimeException("Sem permissão para enviar lembrete");
        }

        if (request.getStatus() != SignatureRequestStatus.PENDING) {
            throw new RuntimeException("Só é possível enviar lembrete para solicitações pendentes");
        }

        emailService.sendSignatureReminder(
                request.getSignerEmail(),
                request.getSignerName(),
                document.getTitle(),
                document.getOwnerName(),
                request.getToken()
        );

        log.info("Lembrete enviado para {} sobre documento {}", request.getSignerEmail(), document.getId());
    }

    @Override
    public byte[] getCurrentPdfForRequest(String requestId) {
        SignatureRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new RuntimeException("Solicitação não encontrada"));

        SignatureDocument document = documentRepository.findById(request.getDocumentId())
                .orElseThrow(() -> new RuntimeException("Documento não encontrado"));

        return documentServiceImpl.loadFromGridFs(document.getCurrentFileId());
    }

    private void notifyCompletion(SignatureDocument document) {
        emailService.sendDocumentCompleted(
                document.getOwnerEmail(),
                document.getOwnerName(),
                document.getTitle(),
                document.getId()
        );

        List<SignatureRequest> requests = requestRepository
                .findByDocumentIdOrderBySigningStepAsc(document.getId());
        for (SignatureRequest req : requests) {
            if (req.getStatus() == SignatureRequestStatus.SIGNED) {
                emailService.sendDocumentCompleted(
                        req.getSignerEmail(),
                        req.getSignerName(),
                        document.getTitle(),
                        document.getId()
                );
            }
        }
    }
}
