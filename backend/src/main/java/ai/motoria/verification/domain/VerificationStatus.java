package ai.motoria.verification.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Life of a verification order (add-orden-verificacion, design D2). The service starts only after the payment: PAID is
 * the backoffice queue. WAITING_OWNER exists only for FULL (the owner must bring the vehicle to the partner).
 * CANCELLED closes an order that was never paid; REFUNDED one whose payment was given back.
 */
public enum VerificationStatus {
    PENDING_PAYMENT,
    PAID,
    IN_PROGRESS,
    WAITING_OWNER,
    DELIVERED,
    CANCELLED,
    REFUNDED;

    /** Paid and not delivered: the backoffice still owes the service (or a refund). */
    public static final Set<VerificationStatus> OPEN_PAID = EnumSet.of(PAID, IN_PROGRESS, WAITING_OWNER);

    public boolean isClosed() {
        return this == DELIVERED || this == CANCELLED || this == REFUNDED;
    }
}
