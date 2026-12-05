package ai.motoria.inspection.domain;

/**
 * PROPOSED by the model, CONFIRMED or DISMISSED by the analyst. Dismissed findings do not count for the level nor
 * appear in the buyer report.
 */
public enum FindingStatus {
    PROPOSED,
    CONFIRMED,
    DISMISSED
}
