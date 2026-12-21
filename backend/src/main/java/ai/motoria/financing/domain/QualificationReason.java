package ai.motoria.financing.domain;

/** Why a request is not a qualified lead (add-estudio-crediticio D9). The portals translate them. */
public enum QualificationReason {
    MISSING_VEHICLE,
    MISSING_AMOUNT,
    MISSING_DOWN_PAYMENT,
    MISSING_TERM,
    IDENTITY_NOT_VERIFIED,
    NO_BANK_CONSENT,
    INVALID_PHONE,
    DUPLICATE,
    PRIOR_CONTACT
}
