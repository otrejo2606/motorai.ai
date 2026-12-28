package ai.motoria.inspection.domain;

/**
 * How a code reached the inspection (add-lectura-obd, design D2): typed by the workshop (MANUAL), read from the report
 * by Motoria's rules (RULES) or proposed by the AI reading of the report (AI). Every code is confirmed by the workshop.
 */
public enum ObdCodeOrigin {
    MANUAL,
    RULES,
    AI
}
