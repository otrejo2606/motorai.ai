package ai.motoria.ai.integration;

/**
 * Answer of the inspection vision model before validation.
 *
 * @param body         JSON object returned by the model; validated by {@code InspectionVisionValidator}
 * @param modelVersion version of the model that answered (stored with the inference)
 * @param latencyMs    measured by the adapter
 */
public record InspectionVisionModelAnswer(
        String body,
        String modelVersion,
        long latencyMs) {
}
