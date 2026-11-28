package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotNull;

/**
 * true: the ADMIN checked the certification against the public DNN or Colegio lookup (or the policy / signature
 * certificate); false: withdraws the verification.
 */
public record VerifyCredentialRequest(@NotNull Boolean verified) {
}
