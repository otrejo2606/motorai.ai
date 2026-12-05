package ai.motoria.common.port;

import java.time.Instant;
import java.util.UUID;

/**
 * @param level  AI_INSPECTED, PARTNER_INSPECTED or MOTORIA_CERTIFIED
 * @param status ACTIVE, SUPERSEDED, REVOKED or EXPIRED
 */
public record CertificationSnapshot(
        UUID id,
        UUID inspectionId,
        UUID listingId,
        String level,
        String status,
        Instant issuedAt,
        Instant validUntil) {

    public static final String STATUS_ACTIVE = "ACTIVE";

    public boolean isActiveAt(Instant now) {
        return STATUS_ACTIVE.equals(status) && validUntil != null && validUntil.isAfter(now);
    }
}
