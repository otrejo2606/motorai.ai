package ai.motoria.inspection.domain;

/**
 * Effect of a FAIL result of a checklist item: CAP_LEVEL keeps the inspection below MOTORIA_CERTIFIED.
 */
public enum FailEffect {
    NONE,
    CAP_LEVEL
}
