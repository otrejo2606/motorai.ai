package ai.motoria.highend.domain;

/** PENDING until the backoffice checks it: VERIFIED (seen and genuine), INCLUDED (comes with the car) or REJECTED. */
public enum DocumentStatus {
    PENDING,
    VERIFIED,
    INCLUDED,
    REJECTED;

    public boolean accepted() {
        return this == VERIFIED || this == INCLUDED;
    }
}
