package ai.motoria.ai.integration;

import java.util.List;

/**
 * Port to Motoria's own inspection vision model (add-inspeccion-ia-certificacion design D4, owner decision of
 * 2026-11-27): damage detection on the accepted photos of an inspection, served by Motoria on its own network like the
 * photo angle classifier of add-captura-guiada-fotos. No external vision provider is used. Selected by
 * motoria.ai.inspection-vision.provider ("stub", the default, or "http"). Adapters never log the images.
 */
public interface InspectionVisionModelPort {

    /**
     * @param photos accepted photos of one inspection, one per protocol slot, as JPEG without metadata in base64
     * @return the JSON answer of the model (schema of {@code InspectionVisionValidator}), its version and latency
     * @throws InspectionVisionModelUnavailableException when the model is not configured, fails or times out
     */
    InspectionVisionModelAnswer analyze(List<InspectionVisionModelPhoto> photos);

    String providerName();
}
