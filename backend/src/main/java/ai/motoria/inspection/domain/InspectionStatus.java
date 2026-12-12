package ai.motoria.inspection.domain;

import java.util.List;

public enum InspectionStatus {
    /** add-cobros-motoria: waits for the fee before the analysis or the appointment. */
    AWAITING_PAYMENT,
    AWAITING_APPOINTMENT,
    SCHEDULED,
    CAPTURING,
    ANALYZING,
    IN_REVIEW,
    COMPLETED,
    REJECTED,
    CANCELLED;

    public static final List<InspectionStatus> ACTIVE = List.of(AWAITING_PAYMENT, AWAITING_APPOINTMENT, SCHEDULED, CAPTURING, ANALYZING,
            IN_REVIEW);

    public boolean isActive() {
        return ACTIVE.contains(this);
    }

    public boolean isClosed() {
        return this == COMPLETED || this == REJECTED || this == CANCELLED;
    }
}
