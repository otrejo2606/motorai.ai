package ai.motoria.notary.dto;

import jakarta.validation.constraints.Size;

/**
 * Optional for the parties; required when Motoria cancels (TRANSFER_REASON_REQUIRED).
 */
public record CancelTransferRequest(@Size(max = 500) String reason) {
}
