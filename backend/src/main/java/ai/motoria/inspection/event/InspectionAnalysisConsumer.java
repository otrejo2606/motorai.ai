package ai.motoria.inspection.event;

import ai.motoria.common.event.DomainEventEnvelope;
import ai.motoria.common.event.EventType;
import ai.motoria.inspection.service.InspectionAnalysisService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

import java.util.UUID;

/**
 * Runs the analysis when the photo set of an inspection is complete (inspection.photos.submitted). Model failures are
 * absorbed by the analysis (AI_ANALYSIS_FAILED); anything else is rejected to the DLQ.
 */
@ApplicationScoped
public class InspectionAnalysisConsumer {

    private final ObjectMapper objectMapper;
    private final InspectionAnalysisService analysisService;

    @Inject
    public InspectionAnalysisConsumer(ObjectMapper objectMapper, InspectionAnalysisService analysisService) {
        this.objectMapper = objectMapper;
        this.analysisService = analysisService;
    }

    @Incoming("inspection-photos-submitted-in")
    @Blocking
    public void onPhotosSubmitted(String rawEvent) {
        DomainEventEnvelope<SubmittedPayload> envelope;
        try {
            envelope = objectMapper.readValue(rawEvent, new TypeReference<>() {
            });
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Unable to deserialize inspection event", exception);
        }
        if (!EventType.INSPECTION_PHOTOS_SUBMITTED.routingKey().equals(envelope.eventType())) {
            Log.warnf("Ignoring unexpected inspection event type %s", envelope.eventType());
            return;
        }
        SubmittedPayload payload = envelope.payload();
        if (payload == null || payload.inspectionId() == null) {
            throw new IllegalArgumentException("Incomplete inspection.photos.submitted payload");
        }
        analysisService.analyze(payload.inspectionId(), envelope.correlationId());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SubmittedPayload(
            UUID inspectionId,
            String mode) {
    }
}
