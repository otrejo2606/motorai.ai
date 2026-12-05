package ai.motoria.listing.domain;

/**
 * Certification level shown on a listing (F2 design D6), copied from listing.certification.completed. The registry
 * trust level (TrustLevel) is a separate verification and does not change.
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
