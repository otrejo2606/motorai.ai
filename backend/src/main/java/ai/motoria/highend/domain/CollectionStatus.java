package ai.motoria.highend.domain;

/** The seller marks a collection vehicle (PENDING); only the backoffice approves it. */
public enum CollectionStatus {
    NONE,
    PENDING,
    APPROVED,
    REJECTED
}
