package ai.motoria.carservice.domain;

/**
 * PENDING_PAYMENT holds the slot until the charge is paid or its hold ends; CONFIRMED is paid and booked; the partner
 * marks it COMPLETED or NO_SHOW; CANCELLED by the customer (refunded) or EXPIRED without payment.
 */
public enum BookingStatus {
    PENDING_PAYMENT,
    CONFIRMED,
    COMPLETED,
    CANCELLED,
    EXPIRED,
    NO_SHOW
}
