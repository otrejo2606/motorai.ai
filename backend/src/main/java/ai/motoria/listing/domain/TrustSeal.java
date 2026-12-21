package ai.motoria.listing.domain;

import java.time.Instant;
import java.util.List;

/**
 * The «Motoria Trust Verified» seal of a listing at a given moment (add-sello-trust-verified).
 *
 * @param validUntil        the first review expiry while the seal is ACTIVE, null otherwise
 * @param criticalReasons   critical codes that keep the seal suspended (waived ones are not here)
 * @param observations      minor observations, plus the critical codes the backoffice lifted with a note: always
 *                          visible next to the seal
 * @param suspensionReasons reasons of the suspension while SUSPENDED, empty otherwise
 * @param suspendedSince    when the suspension started (as recorded by the last refresh), null when not suspended
 */
public record TrustSeal(
        TrustSealStatus status,
        Instant validUntil,
        Review registry,
        Review aiInspection,
        Review mechanicalReview,
        List<String> criticalReasons,
        List<String> observations,
        List<TrustSealSuspensionReason> suspensionReasons,
        Instant suspendedSince) {

    public boolean isActive() {
        return status == TrustSealStatus.ACTIVE;
    }

    public boolean isSuspended() {
        return status == TrustSealStatus.SUSPENDED;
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
