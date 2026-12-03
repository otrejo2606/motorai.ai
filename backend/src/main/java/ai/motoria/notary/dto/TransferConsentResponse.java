package ai.motoria.notary.dto;

import java.time.Instant;

/**
 * State of one party's consent: {@code granted} is true while it is in force (given and not revoked).
 */
public record TransferConsentResponse(
        boolean granted,
        String version,
        Instant grantedAt,
        Instant revokedAt) {
}
