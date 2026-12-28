package ai.motoria.financing.domain;

/** What a commission line pays for (add-estudio-crediticio D12). At most one of each per request. */
public enum CommissionKind {
    REQUEST_FEE,
    DISBURSEMENT_FEE,
    LEASING_FEE
}
