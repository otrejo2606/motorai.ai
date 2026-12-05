package ai.motoria.certification.event;

import ai.motoria.certification.service.CertificationIssuer;
import ai.motoria.common.event.DomainEventEnvelope;
import ai.motoria.common.event.EventType;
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
 * Issues the certificate when an inspection closes with a level (inspection.completed, F2 design D1). Replaces the
 * F1 placeholder consumer of listing.certification.requested, which only logged.
 */
@ApplicationScoped
public class CertificationEventConsumer {

    private final ObjectMapper objectMapper;
    private final CertificationIssuer certificationIssuer;

    @Inject
    public CertificationEventConsumer(ObjectMapper objectMapper, CertificationIssuer certificationIssuer) {
        this.objectMapper = objectMapper;
        this.certificationIssuer = certificationIssuer;
    }

    @Incoming("certification-inspection-completed-in")
    @Blocking
    public void onInspectionCompleted(String rawEvent) {
        DomainEventEnvelope<InspectionCompletedPayload> envelope;
        try {
            envelope = objectMapper.readValue(rawEvent, new TypeReference<>() {
            });
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Unable to deserialize inspection event", exception);
        }
        if (!EventType.INSPECTION_COMPLETED.routingKey().equals(envelope.eventType())) {
            Log.warnf("Ignoring unexpected certification event type %s", envelope.eventType());
            return;
        }
        InspectionCompletedPayload payload = envelope.payload();
        if (payload == null || payload.inspectionId() == null || payload.listingId() == null || payload.vehicleId() == null) {
            throw new IllegalArgumentException("Incomplete inspection.completed payload");
        }
        certificationIssuer.handleInspectionCompleted(payload.inspectionId(), payload.listingId(), payload.vehicleId(),
                payload.outcome(), payload.level());
    }

    /**
     * @param outcome COMPLETED or REJECTED
     * @param level   final level; null or NOT_CERTIFIED issues nothing
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record InspectionCompletedPayload(
            UUID inspectionId,
            UUID listingId,
            UUID vehicleId,
            String outcome,
            String level) {
    }
}
