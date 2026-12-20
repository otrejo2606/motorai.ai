package ai.motoria.listing.domain;

import java.time.Instant;
import java.util.List;

/**
 * The «Motoria Trust Verified» seal of a listing at a given moment (add-sello-trust-verified).
 *
 * @param validUntil the first review expiry while the seal is ACTIVE, null otherwise
 */
public record TrustSeal(
        TrustSealStatus status,
        Instant validUntil,
        Review registry,
        Review aiInspection,
        Review mechanicalReview,
        List<String> criticalReasons,
        List<String> observations) {

    public boolean isActive() {
        return status == TrustSealStatus.ACTIVE;
    }

    /**
     * One of the three reviews.
     *
     * @param completedAt null when the review was never done
     * @param validUntil  null when the review was never done
     * @param current     done and still inside its validity
     */
    public record Review(Instant completedAt, Instant validUntil, boolean current) {
    }
}
