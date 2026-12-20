package ai.motoria.verification.domain;

/**
 * BASIC: «Expediente digital» (registry check and AI visual review of the photos provided). FULL: «Evaluación
 * completa» (BASIC plus the in-person mechanical review at a partner, which needs the owner's consent).
 */
public enum VerificationLevel {
    BASIC,
    FULL;

    public boolean needsMechanicalReview() {
        return this == FULL;
    }
}
