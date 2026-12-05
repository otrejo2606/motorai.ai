package ai.motoria.inspection.domain;

/**
 * Alerts raised by the inspection rules (F2 design D6) with their default severity, whether they are a fraud signal,
 * whether they block certification while open, and whether they send the case to the analyst.
 */
public enum AlertCode {
    AI_ANALYSIS_FAILED(AlertSeverity.MEDIUM, false, false, true),
    LOW_CONFIDENCE(AlertSeverity.MEDIUM, false, false, true),
    ODOMETER_UNREADABLE(AlertSeverity.MEDIUM, false, false, false),
    ODOMETER_ROLLBACK(AlertSeverity.HIGH, true, false, true),
    ODOMETER_BELOW_DECLARED_HISTORY(AlertSeverity.MEDIUM, false, false, false),
    ODOMETER_DECLARED_MISMATCH(AlertSeverity.MEDIUM, false, false, false),
    VIN_MISMATCH(AlertSeverity.HIGH, true, true, true),
    VIN_UNREADABLE(AlertSeverity.MEDIUM, false, false, false),
    PLATE_MISMATCH(AlertSeverity.HIGH, true, true, true),
    COLOR_MISMATCH(AlertSeverity.MEDIUM, false, false, false),
    PHOTO_REUSED(AlertSeverity.HIGH, true, false, true),
    PHOTO_OTHER_VEHICLE(AlertSeverity.HIGH, true, false, true),
    PHOTO_EDIT_SUSPECTED(AlertSeverity.MEDIUM, false, false, false),
    PHOTO_METADATA_MISSING(AlertSeverity.LOW, false, false, false),
    STRUCTURAL_DAMAGE(AlertSeverity.HIGH, false, false, true),
    CAPTURE_OUTSIDE_PARTNER(AlertSeverity.MEDIUM, false, false, false),
    CAPTURE_LOCATION_MISSING(AlertSeverity.LOW, false, false, false),
    OBD_ACTIVE_CODES(AlertSeverity.MEDIUM, false, false, false),
    CHECKLIST_FAILED(AlertSeverity.MEDIUM, false, false, false),
    CHECKLIST_INCOMPLETE(AlertSeverity.LOW, false, false, false);

    private final AlertSeverity severity;
    private final boolean fraudSignal;
    private final boolean blocking;
    private final boolean requiresReview;

    AlertCode(AlertSeverity severity, boolean fraudSignal, boolean blocking, boolean requiresReview) {
        this.severity = severity;
        this.fraudSignal = fraudSignal;
        this.blocking = blocking;
        this.requiresReview = requiresReview;
    }

    public AlertSeverity severity() {
        return severity;
    }

    public boolean fraudSignal() {
        return fraudSignal;
    }

    /**
     * While open or confirmed, the maximum level is NOT_CERTIFIED.
     */
    public boolean blocking() {
        return blocking;
    }

    public boolean requiresReview() {
        return requiresReview;
    }
}
