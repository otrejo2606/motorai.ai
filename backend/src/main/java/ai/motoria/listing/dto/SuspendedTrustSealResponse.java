package ai.motoria.listing.dto;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealSuspensionReason;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One row of the «Sellos suspendidos» queue of the backoffice (add-sello-trust-verified D7). */
public record SuspendedTrustSealResponse(
        UUID listingId,
        String publicCode,
        String title,
        String brand,
        String model,
        Integer modelYear,
        ListingStatus listingStatus,
        Instant suspendedSince,
        List<TrustSealSuspensionReason> suspensionReasons,
        List<String> criticalReasons,
        Instant damageReportedAt,
        String damageReportNote) {

    public static SuspendedTrustSealResponse of(Listing listing, TrustSeal seal) {
        return new SuspendedTrustSealResponse(listing.getId(), listing.getPublicCode(), listing.getTitle(),
                listing.getBrand(), listing.getModel(), listing.getModelYear(), listing.getStatus(),
                listing.getSealSuspendedAt(), listing.getSealSuspensionReasons(), seal.criticalReasons(),
                listing.getSealDamageReportedAt(), listing.getSealDamageReportNote());
    }
}
