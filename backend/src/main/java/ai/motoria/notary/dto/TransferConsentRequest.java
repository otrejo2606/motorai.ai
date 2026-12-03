package ai.motoria.notary.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Grant ({@code granted = true}, with the version of the text read) or revoke the consent to share the party's contact
 * data with the notary of the transfer.
 */
public record TransferConsentRequest(
        @NotNull Boolean granted,
        @Size(max = 20) String consentVersion) {
}
