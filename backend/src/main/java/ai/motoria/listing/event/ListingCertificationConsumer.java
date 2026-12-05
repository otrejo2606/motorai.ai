package ai.motoria.listing.event;

import ai.motoria.common.event.DomainEventEnvelope;
import ai.motoria.common.event.EventType;
import ai.motoria.listing.service.ListingCertificationService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

import java.time.Instant;
import java.util.UUID;

/**
 * Copies the certificate level and validity to the listing (listing.certification.completed, F2 design D1).
 */
@ApplicationScoped
public class ListingCertificationConsumer {

    private final ObjectMapper objectMapper;
    private final ListingCertificationService listingCertificationService;

    @Inject
    public ListingCertificationConsumer(ObjectMapper objectMapper, ListingCertificationService listingCertificationService) {
        this.objectMapper = objectMapper;
        this.listingCertificationService = listingCertificationService;
    }

    @Incoming("listing-certification-completed-in")
    @Blocking
    public void onCertificationCompleted(String rawEvent) {
        DomainEventEnvelope<CertificationPayload> envelope;
        try {
            envelope = objectMapper.readValue(rawEvent, new TypeReference<>() {
            });
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Unable to deserialize listing certification event", exception);
        }
        if (!EventType.LISTING_CERTIFICATION_COMPLETED.routingKey().equals(envelope.eventType())) {
            Log.warnf("Ignoring unexpected listing event type %s", envelope.eventType());
            return;
        }
        CertificationPayload payload = envelope.payload();
        if (payload == null || payload.listingId() == null || payload.certificationId() == null || payload.status() == null) {
            throw new IllegalArgumentException("Incomplete listing.certification.completed payload");
        }
        listingCertificationService.apply(payload.listingId(), payload.certificationId(), payload.inspectionId(),
                payload.status(), payload.level(), payload.validUntil());
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CertificationPayload(
            UUID listingId,
            UUID certificationId,
            UUID inspectionId,
            String status,
            String level,
            Instant validUntil) {
    }
}
