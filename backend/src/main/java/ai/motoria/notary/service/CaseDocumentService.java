package ai.motoria.notary.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.common.port.MediaSnapshot;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.CaseDocumentType;
import ai.motoria.notary.domain.TransferDocument;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferDocumentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Documents of the file (add-modulo-notarios D5). The file is a confirmed private NOTARY_DOCUMENT (PDF, JPEG or PNG)
 * uploaded by the same person; it is read only through a short-lived signed URL and every read is logged.
 */
@ApplicationScoped
public class CaseDocumentService {

    static final String KIND = "NOTARY_DOCUMENT";
    static final Set<String> CONTENT_TYPES = Set.of("application/pdf", "image/jpeg", "image/png");
    static final String READ_PURPOSE = "NOTARY_CASE_DOCUMENT";

    @Inject
    TransferDocumentRepository documentRepository;

    @Inject
    MediaPort mediaPort;

    @Inject
    CaseEventLog eventLog;

    /**
     * @param party SELLER, BUYER (the uploader's own side) or NOTARY
     */
    public TransferDocument upload(TransferRequest transfer, CaseDocumentType type, String party, UUID mediaId,
                                   UUID uploader, boolean byNotary, String role) {
        MediaSnapshot media = mediaPort.findMedia(mediaId)
                .filter(candidate -> uploader.equals(candidate.ownerId()) && KIND.equals(candidate.kind())
                        && candidate.isConfirmed() && CONTENT_TYPES.contains(candidate.contentType()))
                .orElseThrow(() -> new BusinessRuleException(TransferErrorCodes.CASE_DOCUMENT_INVALID,
                        "The file must be a confirmed document (PDF, JPEG or PNG) uploaded by you"));
        Instant now = Instant.now();
        documentRepository.findCurrent(transfer.getId(), type, party).ifPresent(previous -> {
            previous.supersede(now);
            documentRepository.flush();
        });
        TransferDocument document = TransferDocument.upload(transfer.getId(), type, party, media.id(), uploader,
                byNotary, now);
        documentRepository.persist(document);
        eventLog.record(transfer, uploader.toString(), role, CaseAction.DOCUMENT_UPLOADED, type.name());
        return document;
    }

    public TransferDocument find(TransferRequest transfer, UUID documentId) {
        return documentRepository.findByIdOptional(documentId)
                .filter(document -> document.getTransferId().equals(transfer.getId()))
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.CASE_DOCUMENT_NOT_FOUND,
                        "Document not found"));
    }

    public MediaReadUrl readUrl(TransferRequest transfer, TransferDocument document, String actor, String role) {
        eventLog.record(transfer, actor, role, CaseAction.DOWNLOADED_DOCUMENT, document.getDocumentType().name());
        return mediaPort.createReadUrl(document.getMediaId(), READ_PURPOSE);
    }
}
