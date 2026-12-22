package ai.motoria.parts.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Status of an order (add-marketplace-accesorios). Online: PENDING_PAYMENT → PAID → CONFIRMED → DELIVERED →
 * COMPLETED (when the return window closes). Paid at the store: RESERVED → CONFIRMED → DELIVERED → COMPLETED. Ends:
 * EXPIRED (never paid), REJECTED or CANCELLED (refunded when paid), RETURNED (return accepted, refunded) and REFUNDED
 * (refund granted by the backoffice after completion).
 */
public enum OrderStatus {
    PENDING_PAYMENT,
    PAID,
    RESERVED,
    CONFIRMED,
    DELIVERED,
    COMPLETED,
    EXPIRED,
    REJECTED,
    CANCELLED,
    RETURNED,
    REFUNDED;

    /** Orders that still hold stock. */
    public static final Set<OrderStatus> HOLDING = EnumSet.of(PENDING_PAYMENT, PAID, RESERVED, CONFIRMED);

    /** Orders the store still has to act on. */
    public static final Set<OrderStatus> OPEN = EnumSet.of(PAID, RESERVED, CONFIRMED, DELIVERED);

    public boolean isFinal() {
        return this == COMPLETED || this == EXPIRED || this == REJECTED || this == CANCELLED || this == RETURNED
                || this == REFUNDED;
    }
}
