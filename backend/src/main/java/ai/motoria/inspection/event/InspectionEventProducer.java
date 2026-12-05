package ai.motoria.inspection.event;

import ai.motoria.common.event.DomainEventPublisher;
import ai.motoria.common.event.EventType;
import ai.motoria.inspection.domain.Inspection;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Event meaning (F2 design D1): scheduled when the slot is reserved; photos.submitted when the photo set is complete;
 * ai.completed when the model and rule result is stored (review or not); review.required when the case goes to the
 * analyst; completed only when the inspection closes with a decision. Payloads never carry personal data.
 */
@ApplicationScoped
public class InspectionEventProducer {

    private static final String MODULE = "inspection";

    @Inject
    DomainEventPublisher eventPublisher;

    public void scheduled(Inspection inspection) {
        eventPublisher.publish(EventType.INSPECTION_SCHEDULED, MODULE, inspection.getId(),
                new ScheduledPayload(inspection.getId(), inspection.getListingId(), inspection.getPartnerId(),
                        inspection.getAppointmentId(), inspection.getScheduledAt()));
    }

    public void photosSubmitted(Inspection inspection) {
        eventPublisher.publish(EventType.INSPECTION_PHOTOS_SUBMITTED, MODULE, inspection.getId(),
                new PhotosSubmittedPayload(inspection.getId(), inspection.getMode().name()));
    }

    public void aiCompleted(Inspection inspection, boolean reviewRequired) {
        eventPublisher.publish(EventType.INSPECTION_AI_COMPLETED, MODULE, inspection.getId(),
                new AiCompletedPayload(inspection.getId(), inspection.getAiInferenceId(),
                        inspection.getProposedLevel() == null ? null : inspection.getProposedLevel().name(),
                        inspection.getAiConfidence() == null ? null : inspection.getAiConfidence().doubleValue(),
                        reviewRequired));
    }

    public void reviewRequired(Inspection inspection) {
        eventPublisher.publish(EventType.INSPECTION_REVIEW_REQUIRED, MODULE, inspection.getId(),
                new ReviewRequiredPayload(inspection.getId(), List.copyOf(inspection.getReviewReasons())));
    }

    public void completed(Inspection inspection) {
        eventPublisher.publish(EventType.INSPECTION_COMPLETED, MODULE, inspection.getId(),
                new CompletedPayload(inspection.getId(), inspection.getListingId(), inspection.getVehicleId(),
                        inspection.getStatus().name(),
                        inspection.getFinalLevel() == null ? null : inspection.getFinalLevel().name(),
                        inspection.getDecidedAt()));
    }

    public record ScheduledPayload(
            UUID inspectionId,
            UUID listingId,
            UUID partnerId,
            UUID appointmentId,
            Instant startsAt) {
    }

    public record PhotosSubmittedPayload(
            UUID inspectionId,
            String mode) {
    }

    public record AiCompletedPayload(
            UUID inspectionId,
            UUID inferenceId,
            String proposedLevel,
            Double confidence,
            boolean reviewRequired) {
    }

    public record ReviewRequiredPayload(
            UUID inspectionId,
            List<String> reasons) {
    }

    /**
     * @param outcome COMPLETED or REJECTED
     */
    public record CompletedPayload(
            UUID inspectionId,
            UUID listingId,
            UUID vehicleId,
            String outcome,
            String level,
            Instant decidedAt) {
    }
}
