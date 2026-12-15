package ai.motoria.financing.domain;

/** Whether the bank's rate stays the same for the whole term. A variable rate makes the simulation a reference. */
public enum RateType {
    FIXED,
    VARIABLE
}
