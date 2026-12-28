package ai.motoria.inspection.domain;

/**
 * What a defect rating of the TIVE card does in Motoria (add-lectura-tive-dekra, design D3), configurable per rating:
 * an amber observation, a red finding that requires a new DEKRA inspection, or a red finding that also suspends the
 * «Motoria Trust Verified» seal for mechanical risk (the existing MECHANICAL_RISK reason).
 */
public enum TiveEffect {
    OBSERVATION,
    REINSPECTION,
    SUSPEND_SEAL;

    public int rank() {
        return ordinal();
    }
}
