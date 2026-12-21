package ai.motoria.financing.domain;

/**
 * The one remuneration mode a bank agreement has active (add-estudio-crediticio D12, Plan maestro «Cómo cobrar por
 * cada solicitud»): a fee per qualified request the bank accepts, or a percentage of the disbursement.
 */
public enum RemunerationMode {
    /** «Por solicitud»: fixed fee in USD, accrued when the bank accepts a qualified request. */
    PER_REQUEST,
    /** «Por desembolso»: percentage of the amount disbursed, accrued when the bank formalizes within the window. */
    PER_DISBURSEMENT
}
