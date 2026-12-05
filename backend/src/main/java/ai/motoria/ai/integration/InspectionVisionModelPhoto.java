package ai.motoria.ai.integration;

/**
 * One photo sent to the inspection vision model.
 *
 * @param slot        protocol slot of the photo (FRONT, REAR, ..., VIN)
 * @param jpegBase64  JPEG without metadata, reduced by {@link VisionImageEncoder}, in base64
 */
public record InspectionVisionModelPhoto(
        String slot,
        String jpegBase64) {
}
