package ai.motoria.verification.domain;

/**
 * Conclusion of the delivered report: nothing relevant, minor observations, or a critical finding (registry impediment,
 * fraud signal, severe or structural damage, same criteria as the «Motoria Trust Verified» seal).
 */
public enum VerificationVerdict {
    NO_FINDINGS,
    OBSERVATIONS,
    CRITICAL
}
