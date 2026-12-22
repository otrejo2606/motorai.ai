package ai.motoria.inspection.domain;

/**
 * State of a code as the scanner report says it (add-lectura-obd, design D2). ACTIVE (confirmed, stored, current) and
 * PERMANENT count as active codes; UNKNOWN (the report does not say) is treated as active for the traffic light and the
 * workshop can correct it; PENDING is at most LOW; HISTORY is informative.
 */
public enum ObdCodeStatus {
    ACTIVE,
    PERMANENT,
    PENDING,
    HISTORY,
    UNKNOWN;

    /** Counts as an active code for the certification level and the seal. */
    public boolean countsAsActive() {
        return this == ACTIVE || this == PERMANENT || this == UNKNOWN;
    }

    /**
     * Precedence when the same code appears several times in a report: a known state beats UNKNOWN, and among the
     * known ones the most serious wins (active > permanent > pending > history).
     */
    public int precedence() {
        return switch (this) {
            case ACTIVE -> 5;
            case PERMANENT -> 4;
            case PENDING -> 3;
            case HISTORY -> 2;
            case UNKNOWN -> 1;
        };
    }
}
