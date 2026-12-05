package ai.motoria.common.port;

import java.util.List;
import java.util.UUID;

/**
 * Validated result of the inspection vision analysis. Values outside the schema were already discarded
 * ({@code discardedValues}).
 *
 * @param succeeded          false when the model could not be called or its output was not valid JSON
 * @param failureCode        stable code when {@code succeeded} is false
 * @param overallConfidence  0..1; 0 when the model did not analyze anything
 * @param odometer           null when not read
 * @param otherVehicleSlots  slots whose photo does not show the same vehicle as the others
 * @param editSuspectedSlots slots whose photo looks digitally edited
 */
public record InspectionVisionResult(
        UUID inferenceId,
        boolean succeeded,
        String failureCode,
        String provider,
        String model,
        String promptVersion,
        double overallConfidence,
        List<VisionDamage> damages,
        VisionReading odometer,
        VisionReading vin,
        VisionReading plate,
        VisionReading color,
        List<String> otherVehicleSlots,
        List<String> editSuspectedSlots,
        int discardedValues) {

    public static InspectionVisionResult failed(UUID inferenceId, String failureCode, String provider, String model,
                                                String promptVersion) {
        return new InspectionVisionResult(inferenceId, false, failureCode, provider, model, promptVersion, 0.0,
                List.of(), null, null, null, null, List.of(), List.of(), 0);
    }
}
