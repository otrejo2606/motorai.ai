package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Reason of a rejection or a suspension, or the comment of a request for corrections (the applicant reads it).
 */
public record NotaryDecisionRequest(@NotBlank @Size(min = 5, max = 1000) String reason) {
}
