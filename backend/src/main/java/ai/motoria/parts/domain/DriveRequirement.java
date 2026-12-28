package ai.motoria.parts.domain;

import java.util.Set;

/**
 * Traction an offer needs (add-accesorios-compatibles): any 4x4 (with or without low range), a 4x4 with low range, or
 * all-wheel drive or 4x4. Compared with the drivetrain codes of the listing ({@code FWD}, {@code RWD}, {@code AWD},
 * {@code FOUR_WD}, {@code FOUR_WD_NO_LOW}).
 */
public enum DriveRequirement {
    FOUR_BY_FOUR(Set.of("FOUR_WD", "FOUR_WD_NO_LOW")),
    LOW_RANGE(Set.of("FOUR_WD")),
    AWD_OR_4X4(Set.of("AWD", "FOUR_WD", "FOUR_WD_NO_LOW"));

    public static final Set<String> DRIVETRAINS = Set.of("FWD", "RWD", "AWD", "FOUR_WD", "FOUR_WD_NO_LOW");

    private final Set<String> drivetrains;

    DriveRequirement(Set<String> drivetrains) {
        this.drivetrains = drivetrains;
    }

    /** Whether a vehicle with this drivetrain code meets it (false for an unknown drivetrain). */
    public boolean satisfiedBy(String drivetrain) {
        return drivetrain != null && drivetrains.contains(drivetrain);
    }

    /** {@code null} for empty text; IllegalArgumentException("requiredDrive") for an unknown value. */
    public static DriveRequirement parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.strip().toUpperCase(java.util.Locale.ROOT).replace(' ', '_');
        return switch (v) {
            case "FOUR_BY_FOUR", "4X4" -> FOUR_BY_FOUR;
            case "LOW_RANGE", "4X4_BAJA", "4X4_CON_BAJA" -> LOW_RANGE;
            case "AWD_OR_4X4", "AWD", "AWD_4X4" -> AWD_OR_4X4;
            default -> throw new IllegalArgumentException("requiredDrive");
        };
    }
}
