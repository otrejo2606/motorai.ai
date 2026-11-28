package ai.motoria.notary.domain;

/**
 * Consents of the notary application (design D10 and D13): personal data processing (Ley 8968) and the allied
 * notary terms. Each one can be withdrawn at any time; the withdrawal is recorded and makes the notary not assignable.
 */
public enum NotaryConsent {
    DATA_PROCESSING,
    TERMS
}
