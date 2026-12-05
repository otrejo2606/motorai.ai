package ai.motoria.partner.service;

import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerQualityPolicy;
import ai.motoria.partner.event.PartnerEventProducer;
import ai.motoria.partner.repository.AppointmentRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.ZonedDateTime;

/**
 * Quality metrics of a partner over the configured window and the administrator alert (F2 design D7).
 * Callers run inside a transaction.
 */
@ApplicationScoped
public class PartnerQualityService {

    @Inject
    AppointmentRepository appointmentRepository;

    @Inject
    PartnerEventProducer partnerEventProducer;

    @Inject
    PartnerSettings settings;

    public PartnerQualityPolicy.Metrics metrics(Partner partner) {
        Instant since = ZonedDateTime.now(settings.zone()).minus(settings.qualityWindow()).toInstant();
        return PartnerQualityPolicy.evaluate(appointmentRepository.listByPartnerSince(partner.getId(), since),
                settings.maxRejectedRatio(), settings.minSessions());
    }

    /**
     * Raises the alert (and publishes partner.quality.alert once) or clears it when the partner is back under the
     * threshold. Suspension stays an administrator decision.
     */
    public void refresh(Partner partner) {
        PartnerQualityPolicy.Metrics metrics = metrics(partner);
        if (metrics.alert()) {
            if (partner.raiseQualityAlert(Instant.now())) {
                partnerEventProducer.qualityAlert(partner.getId(), metrics.rejectedRatio(), metrics.completedSessions());
            }
        } else if (partner.isQualityAlert()) {
            partner.clearQualityAlert();
        }
    }
}
