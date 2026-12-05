package ai.motoria.ai.service;

import ai.motoria.ai.domain.AiInference;
import ai.motoria.ai.domain.AiUseCase;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.exception.InvalidModelOutputException;
import ai.motoria.ai.integration.InspectionVisionModelAnswer;
import ai.motoria.ai.integration.InspectionVisionModelPhoto;
import ai.motoria.ai.integration.InspectionVisionModelPort;
import ai.motoria.ai.integration.InspectionVisionModelUnavailableException;
import ai.motoria.ai.integration.VisionImageEncoder;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.port.InspectionVisionPort;
import ai.motoria.common.port.InspectionVisionRequest;
import ai.motoria.common.port.InspectionVisionResult;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.VisionPhoto;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Use case INSPECTION_VISION (add-inspeccion-ia-certificacion design D4). Reads each accepted photo through the media
 * port (audited access), reduces it and sends it to Motoria's own vision model ({@link InspectionVisionModelPort},
 * served on the private network like the photo angle classifier; owner decision of 2026-11-27: no external vision
 * provider). Validates the JSON answer against the schema and records the inference. Registry values are never sent:
 * the inspection module compares what the model read. With the default stub the result is empty with confidence 0,
 * so every inspection goes to the analyst.
 */
@ApplicationScoped
public class InspectionVisionService implements InspectionVisionPort {

    static final String READ_PURPOSE = "AI_INSPECTION_VISION";
    /** Version of the HTTP contract with the vision service (design D4); stored as the prompt version. */
    static final String CONTRACT_VERSION = "inspection-vision-http-v1";
    static final String UNKNOWN_MODEL = "unknown";

    @Inject
    MediaPort mediaPort;

    @Inject
    VisionImageEncoder imageEncoder;

    @Inject
    InspectionVisionModelPort visionModel;

    @Inject
    InspectionVisionValidator validator;

    @Inject
    AiInferenceRecorder recorder;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "motoria.ai.inspection-vision.max-image-side", defaultValue = "1024")
    int maxImageSide;

    @ConfigProperty(name = "motoria.ai.inspection-vision.max-photos", defaultValue = "14")
    int maxPhotos;

    @Override
    public InspectionVisionResult analyze(InspectionVisionRequest request) {
        List<VisionPhoto> photos = request.photos().stream().limit(Math.max(1, maxPhotos)).toList();
        String provider = visionModel.providerName();
        ObjectNode inputRefs = objectMapper.createObjectNode();
        ArrayNode refs = inputRefs.putArray("photos");
        for (VisionPhoto photo : photos) {
            refs.addObject().put("slot", photo.slot()).put("mediaId", photo.mediaId().toString());
        }
        String inputRefsJson = inputRefs.toString();

        if (photos.isEmpty()) {
            return fail(request, provider, UNKNOWN_MODEL, inputRefsJson, AiErrorCodes.AI_DOCUMENT_UNAVAILABLE, null);
        }

        List<InspectionVisionModelPhoto> images = new ArrayList<>(photos.size());
        Set<String> sentSlots = new LinkedHashSet<>();
        try {
            for (VisionPhoto photo : photos) {
                byte[] content = mediaPort.readContent(photo.mediaId(), READ_PURPOSE);
                images.add(new InspectionVisionModelPhoto(photo.slot(), imageEncoder.toJpegBase64(content, maxImageSide)));
                sentSlots.add(photo.slot());
            }
        } catch (MotoriaException exception) {
            return fail(request, provider, UNKNOWN_MODEL, inputRefsJson, AiErrorCodes.AI_DOCUMENT_UNAVAILABLE, null);
        } catch (UncheckedIOException exception) {
            return fail(request, provider, UNKNOWN_MODEL, inputRefsJson, AiErrorCodes.AI_DOCUMENT_UNREADABLE, null);
        }

        InspectionVisionModelAnswer answer;
        try {
            answer = visionModel.analyze(images);
        } catch (InspectionVisionModelUnavailableException exception) {
            Log.warnv("Inspection vision failed for inspection {0}: {1}", request.inspectionId(), exception.getCode());
            return fail(request, provider, UNKNOWN_MODEL, inputRefsJson, exception.getCode(), null);
        }

        InspectionVisionValidator.VisionOutput output;
        try {
            output = validator.validate(answer.body(), sentSlots);
        } catch (InvalidModelOutputException exception) {
            return fail(request, provider, answer.modelVersion(), inputRefsJson, AiErrorCodes.AI_OUTPUT_INVALID,
                    answer.latencyMs());
        }

        AiInference inference = AiInference.start(AiUseCase.INSPECTION_VISION, provider, answer.modelVersion(),
                CONTRACT_VERSION, request.inspectionId(), inputRefsJson, request.correlationId());
        InspectionVisionResult result = new InspectionVisionResult(
                inference.getId(),
                true,
                null,
                provider,
                answer.modelVersion(),
                CONTRACT_VERSION,
                output.overallConfidence(),
                output.damages(),
                output.odometer(),
                output.vin(),
                output.plate(),
                output.color(),
                output.otherVehicleSlots(),
                output.editSuspectedSlots(),
                output.discardedValues());
        // Local model: no tokens and no cost per call.
        inference.succeed(
                stored(result),
                BigDecimal.valueOf(output.overallConfidence()).setScale(4, RoundingMode.HALF_UP),
                "photos=" + photos.size() + "; damages=" + output.damages().size() + "; discardedInvalid="
                        + output.discardedValues(),
                answer.latencyMs(),
                null,
                null,
                BigDecimal.ZERO);
        recorder.save(inference);
        return result;
    }

    @Override
    public void recordHumanDecision(UUID inferenceId, String reviewer, String decision) {
        if (inferenceId != null) {
            recorder.recordHumanDecision(inferenceId, reviewer, decision);
        }
    }

    private String stored(InspectionVisionResult result) {
        try {
            return objectMapper.writeValueAsString(result);
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private InspectionVisionResult fail(InspectionVisionRequest request, String provider, String model,
                                        String inputRefs, String code, Long latencyMs) {
        AiInference inference = AiInference.start(AiUseCase.INSPECTION_VISION, provider, model, CONTRACT_VERSION,
                request.inspectionId(), inputRefs, request.correlationId());
        inference.fail(code, latencyMs);
        recorder.save(inference);
        return InspectionVisionResult.failed(inference.getId(), code, provider, model, CONTRACT_VERSION);
    }
}
