package ai.motoria.assistedsale.domain;

/** Charge of the commission of a closed sale. */
public enum CommissionChargeStatus {
    /** Nothing to charge: commission 0 (not attributable, or fully covered by the credit). */
    NONE,
    /** Charge opened; the seller pays through the checkout (or OmniaBrain bills it). */
    PENDING,
    PAID,
    /** The checkout expired or failed; the backoffice can issue it again. */
    UNPAID,
    /** No payment provider was configured at the closing; the backoffice issues it later. */
    NO_PROVIDER
}
