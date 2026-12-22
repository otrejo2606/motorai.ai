package ai.motoria.financing.domain;

/** Why a request is not a qualified lead (add-estudio-crediticio D9). The portals translate them. */
public enum QualificationReason {
    MISSING_VEHICLE,
    MISSING_AMOUNT,
    /**
     * No longer produced: the down payment is not a requirement of a qualified request (December 2026). Kept so that
     * requests evaluated before still read.
     */
    MISSING_DOWN_PAYMENT,
    MISSING_TERM,
    /** The request lacks the capacity analysis of the buyer's budget. */
    MISSING_CAPACITY,
    IDENTITY_NOT_VERIFIED,
    NO_BANK_CONSENT,
    INVALID_PHONE,
    DUPLICATE,
    PRIOR_CONTACT
}
