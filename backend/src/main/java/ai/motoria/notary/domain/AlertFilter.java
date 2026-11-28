package ai.motoria.notary.domain;

/**
 * Expiry filter of the backoffice queue (design D6): every application, those with an expiry within the warning days,
 * or those with an expiry already passed.
 */
public enum AlertFilter {
    ANY,
    EXPIRING_SOON,
    EXPIRED
}
