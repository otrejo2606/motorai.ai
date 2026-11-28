package ai.motoria.notary.dto;

import ai.motoria.notary.domain.ExpiryAlert;
import ai.motoria.notary.domain.NotaryCredential;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Verification of one certification: declared by the notary, verified by Motoria (who and when).
 *
 * @param required false for the digital signature when the notary declares none
 */
public record NotaryCredentialResponse(
        NotaryCredential credential,
        boolean required,
        boolean verified,
        String verifiedBy,
        Instant verifiedAt,
        LocalDate expiresOn,
        ExpiryAlert alert) {
}
