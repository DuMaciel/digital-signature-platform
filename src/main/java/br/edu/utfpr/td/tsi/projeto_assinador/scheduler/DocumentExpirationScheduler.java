package br.edu.utfpr.td.tsi.projeto_assinador.scheduler;

import br.edu.utfpr.td.tsi.projeto_assinador.model.SignatureDocument;
import br.edu.utfpr.td.tsi.projeto_assinador.model.SignatureRequest;
import br.edu.utfpr.td.tsi.projeto_assinador.model.enums.DocumentStatus;
import br.edu.utfpr.td.tsi.projeto_assinador.model.enums.SignatureRequestStatus;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.SignatureDocumentRepository;
import br.edu.utfpr.td.tsi.projeto_assinador.repository.SignatureRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DocumentExpirationScheduler {

    private final SignatureDocumentRepository documentRepository;
    private final SignatureRequestRepository requestRepository;

    @Scheduled(fixedRate = 3600000) // Every hour
    public void expireDocuments() {
        LocalDateTime now = LocalDateTime.now();
        List<SignatureDocument> expiredDocs = documentRepository
                .findByStatusAndExpiresAtBefore(DocumentStatus.PENDING, now);

        for (SignatureDocument doc : expiredDocs) {
            doc.setStatus(DocumentStatus.EXPIRED);
            doc.updateTimestamp();
            documentRepository.save(doc);

            // Expire all pending requests
            List<SignatureRequest> requests = requestRepository
                    .findByDocumentIdOrderBySigningStepAsc(doc.getId());
            for (SignatureRequest req : requests) {
                if (req.getStatus() == SignatureRequestStatus.PENDING) {
                    req.setStatus(SignatureRequestStatus.EXPIRED);
                    req.updateTimestamp();
                    requestRepository.save(req);
                }
            }

            log.info("Documento {} expirado", doc.getId());
        }

        if (!expiredDocs.isEmpty()) {
            log.info("{} documento(s) expirado(s)", expiredDocs.size());
        }
    }
}
