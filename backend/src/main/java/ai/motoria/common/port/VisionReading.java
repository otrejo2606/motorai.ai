package ai.motoria.common.port;

/**
 * A value read in a photo.
 *
 * @param value      for the odometer only digits; for the color a family code (WHITE, BLACK, ...)
 * @param unit       KM or MI for the odometer, null otherwise
 * @param confidence 0..1
 * @param slot       protocol slot where it was read
 */
public record VisionReading(
        String value,
        String unit,
        double confidence,
        String slot) {
}
