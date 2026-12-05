package ai.motoria.inspection.domain;

/**
 * Certification levels from lowest to highest (F2 design D6). NOT_CERTIFIED never issues a certificate.
 */
public enum InspectionLevel {
    NOT_CERTIFIED(0),
    AI_INSPECTED(1),
    PARTNER_INSPECTED(2),
    MOTORIA_CERTIFIED(3);

    private final int rank;

    InspectionLevel(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    public boolean isAbove(InspectionLevel other) {
        return rank > other.rank;
    }

    public static InspectionLevel min(InspectionLevel first, InspectionLevel second) {
        return first.rank <= second.rank ? first : second;
    }
}
