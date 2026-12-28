package ai.motoria.certification.dto;

import ai.motoria.common.port.ListingTrustSealPort;
import ai.motoria.certification.domain.CertificationLevel;
import ai.motoria.certification.domain.CertificationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Public verification of a certificate printed in the report (no listing, vehicle or person data).
 *
 * @param valid     ACTIVE and inside its validity now
 * @param trustSeal «Motoria Trust Verified» seal of the listing now (add-sello-trust-verified), null if unknown
 */
public record CertificationVerificationResponse(
        UUID id,
        UUID inspectionId,
        CertificationLevel level,
        CertificationStatus status,
        boolean valid,
        Instant issuedAt,
        Instant validUntil,
        ListingTrustSealPort.TrustSealSnapshot trustSeal) {
}
