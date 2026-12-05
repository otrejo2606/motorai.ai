package ai.motoria.common.port;

/**
 * Damage proposed by the model. Box coordinates are fractions of the photo (0..1) from its top-left corner.
 *
 * @param panel      catalog code (FRONT_BUMPER, FRONT_LEFT_DOOR, ...)
 * @param damageType SCRATCH, DENT, CRACK, CORROSION, NON_ORIGINAL_PAINT or PANEL_MISALIGNMENT
 * @param severity   MINOR, MODERATE, SEVERE or STRUCTURAL
 * @param slot       protocol slot of the photo where it is visible
 */
public record VisionDamage(
        String panel,
        String damageType,
        String severity,
        String slot,
        double x,
        double y,
        double width,
        double height,
        double confidence) {
}
