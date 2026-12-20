package ai.motoria.listing.domain;

/**
 * Status of the «Motoria Trust Verified» seal of a listing (add-sello-trust-verified, design D2). Only ACTIVE shows the
 * badge; the others tell the seller and the backoffice why it is not shown.
 */
public enum TrustSealStatus {
    /** The three reviews are complete, current and without a critical alert. */
    ACTIVE,
    /** At least one review was never done (or the AI review has no valid certificate behind it). */
    INCOMPLETE,
    /** The three reviews exist but at least one is past its validity. */
    EXPIRED,
    /** A critical alert (registry impediment, fraud signal, severe or structural damage) denies the seal. */
    BLOCKED
}
