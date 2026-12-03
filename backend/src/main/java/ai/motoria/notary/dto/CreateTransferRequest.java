package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * A party of a completed visit asks for the transfer by an allied notary. The consent to share their data with the
 * notary is separate and optional here ({@code shareContactWithNotary}); when given, {@code consentVersion} is the
 * version of the text the person read.
 */
public record CreateTransferRequest(
        @NotNull UUID appointmentId,
        Boolean shareContactWithNotary,
        @Size(max = 20) String consentVersion) {
}
