package ai.motoria.notary.dto;

import ai.motoria.notary.domain.DocumentReviewStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param decision ACCEPTED or REJECTED (REJECTED needs a reason)
 */
public record ReviewNotaryDocumentRequest(
        @NotNull DocumentReviewStatus decision,
        @Size(max = 500) String reason) {
}
