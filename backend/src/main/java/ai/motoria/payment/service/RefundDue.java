package ai.motoria.payment.service;

import java.util.UUID;

/**
 * A charge has a refund to send to its provider (it just became REFUND_PENDING, or an ADMIN asked to send it again).
 * Fired inside the transaction that decided the refund; {@link RefundDispatcher} sends it once that transaction
 * commits, so the provider is never called for a decision that was rolled back.
 */
public record RefundDue(UUID chargeId) {
}
