package ai.motoria.listing.dto;

import ai.motoria.listing.domain.TrustSeal;
import ai.motoria.listing.domain.TrustSealStatus;

import java.time.Instant;
import java.util.List;

/**
 * «Motoria Trust Verified» seal of a listing (add-sello-trust-verified). The badge is shown only when {@code status}
 * is ACTIVE; {@code validUntil} is the first review expiry. Minor observations are always shown next to the seal.
 *
 * @param criticalReasons codes of the critical alerts; only for the seller and the backoffice (null for the public)
 */
public record ListingTrustSealResponse(
        TrustSealStatus status,
        Instant validUntil,
        Review registry,
        Review aiInspection,
        Review mechanicalReview,
        List<String> observations,
        List<String> criticalReasons) {

    public record Review(Instant completedAt, Instant validUntil, boolean current) {

        static Review of(TrustSeal.Review review) {
            return new Review(review.completedAt(), review.validUntil(), review.current());
        }
    }

    public static ListingTrustSealResponse of(TrustSeal seal, boolean privileged) {
        return new ListingTrustSealResponse(seal.status(), seal.validUntil(), Review.of(seal.registry()),
                Review.of(seal.aiInspection()), Review.of(seal.mechanicalReview()), seal.observations(),
                privileged ? seal.criticalReasons() : null);
    }
}
