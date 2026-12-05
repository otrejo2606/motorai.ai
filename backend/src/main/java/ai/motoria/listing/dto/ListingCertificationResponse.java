package ai.motoria.listing.dto;

import ai.motoria.listing.domain.CertificationLevel;

import java.time.Instant;
import java.util.UUID;

/**
 * Valid certificate shown on a listing (F2 design D9); the report is at /inspections/{inspectionId}/report.
 */
public record ListingCertificationResponse(
        UUID certificationId,
        UUID inspectionId,
        CertificationLevel level,
        Instant validUntil) {
}
