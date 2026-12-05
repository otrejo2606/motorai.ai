package ai.motoria.certification.domain;

/**
 * Levels that issue a certificate (F2 design D6). NOT_CERTIFIED never issues one.
 */
public enum CertificationLevel {
    AI_INSPECTED(1),
    PARTNER_INSPECTED(2),
    MOTORIA_CERTIFIED(3);

    private final int rank;

    CertificationLevel(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }
}
