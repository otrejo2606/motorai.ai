package ai.motoria.partner.domain;

public enum AppointmentStatus {
    BOOKED,
    CHECKED_IN,
    COMPLETED,
    CANCELLED,
    NO_SHOW;

    /**
     * Occupies a slot of the partner.
     */
    public boolean isActive() {
        return this == BOOKED || this == CHECKED_IN;
    }
}
