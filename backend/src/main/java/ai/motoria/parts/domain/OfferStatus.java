package ai.motoria.parts.domain;

/** ACTIVE is shown to buyers; PAUSED by the store; BLOCKED by the backoffice (moderation, with a note). */
public enum OfferStatus {
    ACTIVE,
    PAUSED,
    BLOCKED
}
