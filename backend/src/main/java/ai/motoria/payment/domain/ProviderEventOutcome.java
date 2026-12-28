package ai.motoria.payment.domain;

/** What Motoria did with a provider event; kept as the trail of every money movement. */
public enum ProviderEventOutcome {
    PAID,
    FAILED,
    LATE_PAYMENT_REFUND,
    SERVICE_UNAVAILABLE_REFUND,
    AMOUNT_MISMATCH_REFUND,
    RECONCILIATION_REQUIRED,
    IGNORED
}
