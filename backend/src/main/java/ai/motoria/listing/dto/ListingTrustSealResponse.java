package ai.motoria.listing.dto;

import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealStatus;
import ai.motoria.listing.domain.TrustSealSuspensionReason;

import java.time.Instant;
import java.util.List;

/**
 * «Motoria Trust Verified» seal of a listing (add-sello-trust-verified). The badge is shown only when {@code status}
 * is ACTIVE; {@code validUntil} is the first review expiry. Minor observations are always shown next to the seal.
 * While SUSPENDED (design D7) everyone sees the reasons and the date; the codes and the backoffice actions are only
 * for the seller and the backoffice.
 *
 * @param criticalReasons codes of the critical alerts; only for the seller and the backoffice (null for the public)
 * @param review          what the backoffice did about the suspension; null for the public
 * @param mechanicalRiskSources who reported the mechanical risk (workshop, DEKRA TIVE card) while SUSPENDED for
 *                              MECHANICAL_RISK; public because it carries no codes
 */
public record ListingTrustSealResponse(
        TrustSealStatus status,
        Instant validUntil,
        Review registry,
        Review aiInspection,
        Review mechanicalReview,
        List<String> observations,
        List<String> criticalReasons,
        List<TrustSealSuspensionReason> suspensionReasons,
        Instant suspendedSince,
        ProfessionalReview review,
        List<TrustSealSuspensionReason.MechanicalSource> mechanicalRiskSources) {

    public record Review(Instant completedAt, Instant validUntil, boolean current) {

        static Review of(TrustSeal.Review review) {
            return new Review(review.completedAt(), review.validUntil(), review.current());
        }
    }

    /**
     * @param damageReportedAt a new damage reported by the backoffice, pending a newer inspection (null if none)
     * @param liftedAt         last time the backoffice lifted a suspension with a note
     */
    public record ProfessionalReview(Instant damageReportedAt, String damageReportedBy, String damageReportNote,
                                     Instant liftedAt, String liftedBy, String liftNote) {
    }

    public static ListingTrustSealResponse of(TrustSeal seal, boolean privileged) {
        return of(seal, null, privileged);
    }

    public static ListingTrustSealResponse of(TrustSeal seal, Listing listing, boolean privileged) {
        ProfessionalReview review = privileged && listing != null
                ? new ProfessionalReview(listing.getSealDamageReportedAt(), listing.getSealDamageReportedBy(),
                        listing.getSealDamageReportNote(), listing.getSealLiftedAt(), listing.getSealLiftedBy(),
                        listing.getSealLiftNote())
                : null;
        return new ListingTrustSealResponse(seal.status(), seal.validUntil(), Review.of(seal.registry()),
                Review.of(seal.aiInspection()), Review.of(seal.mechanicalReview()), seal.observations(),
                privileged ? seal.criticalReasons() : null, seal.suspensionReasons(), seal.suspendedSince(), review,
                seal.isSuspended() ? TrustSealSuspensionReason.mechanicalSources(seal.criticalReasons()) : List.of());
    }
}
