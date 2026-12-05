package ai.motoria.inspection.domain;

/**
 * OPEN when raised by the rules; the analyst CONFIRMS it or DISMISSES it (a dismissed fraud signal needs a note).
 * Dismissed alerts do not count for the level nor for the review reasons.
 */
public enum AlertStatus {
    OPEN,
    CONFIRMED,
    DISMISSED
}
