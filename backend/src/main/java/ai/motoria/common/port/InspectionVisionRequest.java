package ai.motoria.common.port;

import java.util.List;
import java.util.UUID;

/**
 * @param photos accepted photos of the inspection, one per protocol slot
 */
public record InspectionVisionRequest(
        UUID inspectionId,
        List<VisionPhoto> photos,
        UUID correlationId) {
}
