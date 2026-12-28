package ai.motoria.highend.domain;

/**
 * Reservation with a deposit of a collection listing. PENDING_PAYMENT until the payment module confirms it; ACTIVE
 * keeps the listing «Reservado» until {@code reservedUntil}; EXPIRED when that date passed without a decision; the
 * backoffice then REFUNDS it (the car did not match the specialist's report) or APPLIES it to the purchase.
 * CANCELLED when the payment never arrived.
 */
public enum ReservationStatus {
    PENDING_PAYMENT,
    ACTIVE,
    EXPIRED,
    CANCELLED,
    REFUNDED,
    APPLIED;

    /** Only a paid reservation holds the listing; one waiting for its payment does not block other buyers. */
    public boolean holdsTheListing() {
        return this == ACTIVE;
    }

    public boolean awaitsDecision() {
        return this == ACTIVE || this == EXPIRED;
    }
}
