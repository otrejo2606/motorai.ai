package ai.motoria.listing.domain;

/**
 * Status of the «Motoria Trust Verified» seal of a listing (add-sello-trust-verified, design D2 and D7). Only ACTIVE
 * shows the badge; the others tell the seller, the buyer and the backoffice why it is not shown.
 */
public enum TrustSealStatus {
    /** The three reviews are complete, current and without a critical alert. */
    ACTIVE,
    /** At least one review was never done (or the AI review has no valid certificate behind it): not obtained. */
    INCOMPLETE,
    /** The three reviews exist but at least one is past its validity. */
    EXPIRED,
    /**
     * A reason of {@link TrustSealSuspensionReason} is open (VIN mismatch, critical mechanical risk, registry
     * impediment, new damage or another critical alert): the badge is hidden and the case goes to a professional
     * review. It comes back only when a review clears the reason or the backoffice lifts it with a note.
     */
    SUSPENDED
}
