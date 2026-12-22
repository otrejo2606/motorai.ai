package ai.motoria.parts.domain;

/** A store asks to join (PENDING); the backoffice approves it (ACTIVE) or suspends it. */
public enum StoreStatus {
    PENDING,
    ACTIVE,
    SUSPENDED
}
