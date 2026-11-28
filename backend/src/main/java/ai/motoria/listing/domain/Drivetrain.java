package ai.motoria.listing.domain;

/**
 * Drivetrain declared by the seller: front (4x2), rear (4x2), all-wheel, 4x4 with low range and 4x4 without low range
 * (add-caracteristicas-vehiculo design D9). It replaces the former 4x4, AWD and low-range toggles.
 */
public enum Drivetrain {
    FWD,
    RWD,
    AWD,
    FOUR_WD,
    FOUR_WD_NO_LOW
}
