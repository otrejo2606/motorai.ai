package ai.motoria.common.port;

import java.util.UUID;

/**
 * Implemented by {@code ai} (use case INSPECTION_VISION, F2 design D4). The registry values are never sent to the
 * model: it reads VIN, plate and color and the inspection module compares them.
 */
public interface InspectionVisionPort {

    InspectionVisionResult analyze(InspectionVisionRequest request);

    /**
     * Records the analyst's decision on the inference (APPROVED_AS_PROPOSED, LEVEL_CHANGED or REJECTED).
     */
    void recordHumanDecision(UUID inferenceId, String reviewer, String decision);
}
