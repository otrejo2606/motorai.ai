package ai.motoria.notary.domain;

/**
 * Alert shown in the backoffice for the declared expiries (design D6): EXPIRED when one already passed, EXPIRING_SOON
 * when one ends within the configured warning days (30 by default), NONE otherwise.
 */
public enum ExpiryAlert {
    NONE,
    EXPIRING_SOON,
    EXPIRED
}
