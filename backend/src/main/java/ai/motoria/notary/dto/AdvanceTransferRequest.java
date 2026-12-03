package ai.motoria.notary.dto;

import ai.motoria.notary.domain.TransferStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * The assigned notary moves the transfer: {@code scheduledAt} is required for SCHEDULED; {@code note} is shown to the
 * parties (documents to bring, for instance).
 */
public record AdvanceTransferRequest(
        @NotNull TransferStatus status,
        Instant scheduledAt,
        @Size(max = 1000) String note) {
}
