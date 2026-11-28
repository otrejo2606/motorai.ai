package ai.motoria.notary.dto;

import ai.motoria.notary.domain.DocumentReviewStatus;
import ai.motoria.notary.domain.NotaryDocumentType;

import java.time.Instant;
import java.util.UUID;

/**
 * @param mediaId null when the document was not uploaded yet
 */
public record NotaryDocumentResponse(
        NotaryDocumentType type,
        UUID mediaId,
        DocumentReviewStatus reviewStatus,
        String rejectionReason,
        String reviewedBy,
        Instant reviewedAt,
        Instant uploadedAt) {
}
