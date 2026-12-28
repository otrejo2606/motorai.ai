package ai.motoria.financing.domain;

/**
 * Whether a request counts as a qualified lead for the bank (add-estudio-crediticio D9, D11). Only a qualified request
 * starts {@link #PENDING}; the bank accepts it or rejects it as not qualified, with a reason.
 */
public enum LeadStatus {
    PENDING,
    NOT_QUALIFIED,
    ACCEPTED,
    REJECTED
}
