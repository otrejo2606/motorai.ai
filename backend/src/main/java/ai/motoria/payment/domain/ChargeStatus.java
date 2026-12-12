package ai.motoria.payment.domain;

/**
 * PENDING until the provider confirms; PAID unlocks the service. EXPIRED and FAILED release the reference. Money that
 * Motoria must give back (a late payment, a wrong amount, a service that can no longer be delivered, a decision of the
 * ADMIN) goes through REFUND_PENDING until the provider confirms the refund (REFUNDED).
 */
public enum ChargeStatus {
    PENDING,
    PAID,
    FAILED,
    EXPIRED,
    REFUND_PENDING,
    REFUNDED
}
