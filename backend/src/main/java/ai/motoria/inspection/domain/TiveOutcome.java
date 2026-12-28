package ai.motoria.inspection.domain;

/**
 * Global result of a TIVE card as Motoria classifies it (add-lectura-tive-dekra, design D3): favorable, favorable with
 * minor defects, unfavorable (a new DEKRA inspection is required) or dangerous (it also suspends the seal).
 */
public enum TiveOutcome {
    FAVORABLE,
    FAVORABLE_MINOR,
    UNFAVORABLE,
    DANGEROUS;

    /** The RTV counts as passed only with a favorable result. */
    public boolean passed() {
        return this == FAVORABLE || this == FAVORABLE_MINOR;
    }
}
