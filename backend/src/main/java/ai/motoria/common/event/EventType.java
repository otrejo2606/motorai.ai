package ai.motoria.common.event;

import java.util.Arrays;
import java.util.Optional;

public enum EventType {
    LISTING_CREATED("listing.created"),
    LISTING_UPDATED("listing.updated"),
    LISTING_PUBLISHED("listing.published"),
    LISTING_SOLD("listing.sold"),
    LISTING_CERTIFICATION_REQUESTED("listing.certification.requested"),
    LISTING_CERTIFICATION_COMPLETED("listing.certification.completed"),
    FINANCE_SIMULATION_REQUESTED("finance.simulation.requested"),
    FINANCE_SIMULATION_COMPLETED("finance.simulation.completed"),
    INSPECTION_SCHEDULED("inspection.scheduled"),
    INSPECTION_COMPLETED("inspection.completed"),
    MEDIA_UPLOADED("media.uploaded"),
    AI_PHOTO_ANALYSIS_COMPLETED("ai.photo.analysis.completed"),
    AI_PRICE_RECOMMENDED("ai.price.recommended"),
    PROMOTION_REQUESTED("promotion.requested"),
    VEHICLE_REGISTRY_REQUESTED("vehicle.registry.requested"),
    VEHICLE_REGISTRY_COMPLETED("vehicle.registry.completed"),
    VEHICLE_REGISTRY_REVIEW_REQUIRED("vehicle.registry.review.required"),
    VEHICLE_REGISTRY_ANOMALY_DETECTED("vehicle.registry.anomaly.detected"),
    NOTARY_APPLICATION_SUBMITTED("notary.application.submitted"),
    NOTARY_APPROVED("notary.approved"),
    NOTARY_REJECTED("notary.rejected"),
    NOTARY_CHANGES_REQUESTED("notary.changes.requested"),
    NOTARY_SUSPENDED("notary.suspended"),
    NOTARY_REINSTATED("notary.reinstated"),
    NOTARY_CREDENTIALS_LAPSED("notary.credentials.lapsed"),
    // add-citas-y-compraventa (design D10): no consumer yet; the notification module does not send e-mail today.
    APPOINTMENT_REQUESTED("appointment.requested"),
    APPOINTMENT_CONFIRMED("appointment.confirmed"),
    APPOINTMENT_RESCHEDULE_PROPOSED("appointment.reschedule.proposed"),
    APPOINTMENT_CANCELLED("appointment.cancelled"),
    NOTARY_TRANSFER_REQUESTED("notary.transfer.requested"),
    NOTARY_TRANSFER_ASSIGNED("notary.transfer.assigned"),
    INSPECTION_PHOTOS_SUBMITTED("inspection.photos.submitted"),
    INSPECTION_AI_COMPLETED("inspection.ai.completed"),
    INSPECTION_REVIEW_REQUIRED("inspection.review.required"),
    PARTNER_QUALITY_ALERT("partner.quality.alert"),
    NOTIFICATION_SEND("notification.send");

    private final String routingKey;

    EventType(String routingKey) {
        this.routingKey = routingKey;
    }

    public String routingKey() {
        return routingKey;
    }

    public static Optional<EventType> fromRoutingKey(String routingKey) {
        return Arrays.stream(values())
                .filter(eventType -> eventType.routingKey.equals(routingKey))
                .findFirst();
    }
}
