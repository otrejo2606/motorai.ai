package ai.motoria.notification.event;

import ai.motoria.common.event.DomainEventEnvelope;
import ai.motoria.common.event.EventType;
import ai.motoria.notification.dto.InspectionNotificationCommand;
import ai.motoria.notification.dto.ListingNotificationCommand;
import ai.motoria.notification.dto.VehicleRegistryAnomalyNotificationCommand;
import ai.motoria.notification.dto.VehicleRegistryNotificationCommand;
import ai.motoria.notification.service.NotificationService;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import io.smallrye.reactive.messaging.annotations.Blocking;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.reactive.messaging.Incoming;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class NotificationEventConsumer {

    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    @Inject
    public NotificationEventConsumer(ObjectMapper objectMapper, NotificationService notificationService) {
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
    }

    @Incoming("listing-notification-events-in")
    @Blocking
    public void onListingEvent(String rawEvent) {
        DomainEventEnvelope<JsonNode> envelope = readEnvelope(rawEvent);
        EventType eventType = EventType.fromRoutingKey(envelope.eventType())
                .orElse(null);

        if (eventType == null) {
            Log.warnf("Ignoring unsupported notification event type %s", envelope.eventType());
            return;
        }

        ListingNotificationCommand command = switch (eventType) {
            case LISTING_CREATED -> buildCreatedCommand(envelope, eventType);
            case LISTING_PUBLISHED, LISTING_SOLD, LISTING_CERTIFICATION_REQUESTED -> buildStatusCommand(envelope, eventType);
            default -> null;
        };

        if (command == null) {
            Log.warnf("Ignoring event type %s for notification module", eventType.routingKey());
            return;
        }

        notificationService.handleListingEvent(command);
    }

    /**
     * Vehicle registry events: review.required (backoffice tray), completed (seller can continue) and
     * anomaly.detected (the registry data does not fit the seller).
     */
    @Incoming("notification-vehicle-registry-events-in")
    @Blocking
    public void onVehicleRegistryEvent(String rawEvent) {
        DomainEventEnvelope<JsonNode> envelope = readEnvelope(rawEvent);
        EventType eventType = EventType.fromRoutingKey(envelope.eventType()).orElse(null);
        if (eventType == EventType.VEHICLE_REGISTRY_ANOMALY_DETECTED) {
            VehicleRegistryAnomalyPayload anomaly = convertPayload(envelope.payload(), VehicleRegistryAnomalyPayload.class);
            notificationService.handleVehicleRegistryAnomaly(new VehicleRegistryAnomalyNotificationCommand(
                    eventType,
                    envelope.correlationId(),
                    anomaly.vehicleId(),
                    anomaly.sellerId(),
                    anomaly.anomalies() == null ? List.of() : anomaly.anomalies()));
            return;
        }
        if (eventType != EventType.VEHICLE_REGISTRY_REVIEW_REQUIRED && eventType != EventType.VEHICLE_REGISTRY_COMPLETED) {
            Log.warnf("Ignoring unsupported vehicle notification event type %s", envelope.eventType());
            return;
        }
        VehicleRegistryPayload payload = convertPayload(envelope.payload(), VehicleRegistryPayload.class);
        notificationService.handleVehicleRegistryEvent(new VehicleRegistryNotificationCommand(
                eventType,
                envelope.correlationId(),
                payload.vehicleId(),
                payload.reason(),
                payload.status()));
    }

    /**
     * F2 events (design D1): inspection.scheduled, inspection.review.required, inspection.completed,
     * listing.certification.completed and partner.quality.alert.
     */
    @Incoming("notification-inspection-events-in")
    @Blocking
    public void onInspectionEvent(String rawEvent) {
        DomainEventEnvelope<JsonNode> envelope = readEnvelope(rawEvent);
        EventType eventType = EventType.fromRoutingKey(envelope.eventType()).orElse(null);
        String subjectField = eventType == null ? null : switch (eventType) {
            case INSPECTION_SCHEDULED, INSPECTION_REVIEW_REQUIRED, INSPECTION_COMPLETED -> "inspectionId";
            case LISTING_CERTIFICATION_COMPLETED -> "listingId";
            case PARTNER_QUALITY_ALERT -> "partnerId";
            default -> null;
        };
        if (subjectField == null) {
            Log.warnf("Ignoring unsupported inspection notification event type %s", envelope.eventType());
            return;
        }
        JsonNode subject = envelope.payload() == null ? null : envelope.payload().get(subjectField);
        if (subject == null || !subject.isTextual()) {
            throw new IllegalArgumentException("Incomplete " + envelope.eventType() + " payload");
        }
        notificationService.handleInspectionEvent(new InspectionNotificationCommand(eventType, envelope.correlationId(),
                UUID.fromString(subject.asText())));
    }

    private DomainEventEnvelope<JsonNode> readEnvelope(String rawEvent) {
        try {
            return objectMapper.readValue(rawEvent, new TypeReference<>() {
            });
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Unable to deserialize notification event", exception);
        }
    }

    private ListingNotificationCommand buildCreatedCommand(DomainEventEnvelope<JsonNode> envelope, EventType eventType) {
        ListingCreatedPayload payload = convertPayload(envelope.payload(), ListingCreatedPayload.class);
        return new ListingNotificationCommand(
                eventType,
                envelope.correlationId(),
                envelope.sourceModule(),
                payload.listingId(),
                payload.sellerId(),
                payload.status(),
                payload.price());
    }

    private ListingNotificationCommand buildStatusCommand(DomainEventEnvelope<JsonNode> envelope, EventType eventType) {
        ListingStatusPayload payload = convertPayload(envelope.payload(), ListingStatusPayload.class);
        return new ListingNotificationCommand(
                eventType,
                envelope.correlationId(),
                envelope.sourceModule(),
                payload.listingId(),
                null,
                payload.status(),
                null);
    }

    private <T> T convertPayload(JsonNode payload, Class<T> payloadType) {
        try {
            return objectMapper.treeToValue(payload, payloadType);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Unable to map event payload", exception);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ListingCreatedPayload(
            UUID listingId,
            UUID sellerId,
            UUID vehicleId,
            String status,
            BigDecimal price) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record VehicleRegistryPayload(
            UUID vehicleId,
            String reason,
            String status) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record VehicleRegistryAnomalyPayload(
            UUID vehicleId,
            UUID sellerId,
            List<String> anomalies) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ListingStatusPayload(
            UUID listingId,
            String status) {
    }
}
