package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * A confirmed media object of kind NOTARY_DOCUMENT uploaded by the applicant (POST /media/uploads, then confirm).
 */
public record AttachNotaryDocumentRequest(@NotNull UUID mediaId) {
}
