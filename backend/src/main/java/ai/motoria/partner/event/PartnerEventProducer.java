package ai.motoria.partner.event;

import ai.motoria.common.event.DomainEventPublisher;
import ai.motoria.common.event.EventType;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * partner.quality.alert: a partner exceeded the rejected-photo threshold in the quality window (F2 design D1).
 */
@ApplicationScoped
public class PartnerEventProducer {

    private static final String MODULE = "partner";

    @Inject
    DomainEventPublisher eventPublisher;

    public void qualityAlert(UUID partnerId, double rejectedRatio, int completedSessions) {
        eventPublisher.publish(EventType.PARTNER_QUALITY_ALERT, MODULE, partnerId,
                new PartnerQualityAlertPayload(partnerId, rejectedRatio, completedSessions));
    }

    public record PartnerQualityAlertPayload(
            UUID partnerId,
            double rejectedRatio,
            int completedSessions) {
    }
}
