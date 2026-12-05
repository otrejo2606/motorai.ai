package ai.motoria.inspection.service;

import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.InspectionVisionPort;
import ai.motoria.common.port.InspectionVisionRequest;
import ai.motoria.common.port.InspectionVisionResult;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.SimilarPhoto;
import ai.motoria.common.port.VisionPhoto;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Background analysis of inspection.photos.submitted (F2 design D1 step 3): integrity, vision model and rules. The
 * similarity lookups and the model call run outside any database transaction; each step that writes re-reads and
 * locks the inspection.
 */
@ApplicationScoped
public class InspectionAnalysisService {

    private static final int SIMILAR_LIMIT = 10;

    @Inject
    InspectionAnalysisTx analysisTx;

    @Inject
    MediaPort mediaPort;

    @Inject
    InspectionVisionPort inspectionVisionPort;

    @Inject
    InspectionSettings settings;

    public void analyze(UUID inspectionId, UUID correlationId) {
        Optional<InspectionAnalysisTx.AnalysisInput> input = analysisTx.prepare(inspectionId);
        if (input.isEmpty()) {
            Log.infov("Analysis skipped for inspection {0}: not waiting for it", inspectionId);
            return;
        }
        Map<UUID, List<SimilarPhoto>> similar = new HashMap<>();
        for (VisionPhoto photo : input.get().photos()) {
            try {
                similar.put(photo.mediaId(), mediaPort.findSimilarPhotos(photo.mediaId(), settings.phashMaxDistance(),
                        SIMILAR_LIMIT));
            } catch (MotoriaException exception) {
                Log.warnv("Similar photo lookup failed for inspection {0}: {1}", inspectionId, exception.getCode());
            }
        }
        List<VisionPhoto> accepted = analysisTx.applyIntegrity(inspectionId, similar);
        InspectionVisionResult result = inspectionVisionPort.analyze(
                new InspectionVisionRequest(inspectionId, accepted, correlationId));
        analysisTx.applyVision(inspectionId, result);
    }
}
