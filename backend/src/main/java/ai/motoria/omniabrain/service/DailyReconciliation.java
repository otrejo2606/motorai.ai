package ai.motoria.omniabrain.service;

import ai.motoria.omniabrain.domain.AlertKind;
import ai.motoria.omniabrain.domain.IntegrationAlert;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;

/**
 * Daily reconciliation (design D7): every event sent but not confirmed within the window (24 h by default), and every
 * event that ran out of attempts, raises one alert in the backoffice.
 */
@ApplicationScoped
public class DailyReconciliation {

    static final int LIMIT = 500;

    @Inject
    OutboundEventRepository outbound;

    @Inject
    IntegrationAlertRepository alerts;

    @Inject
    OmniaBrainSettings settings;

    @Scheduled(cron = "{motoria.omniabrain.reconciliation.cron:0 15 6 * * ?}", timeZone = "America/Costa_Rica",
            concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void daily() {
        if (settings.jobsEnabled()) {
            run(Instant.now());
        }
    }

    /** @return alerts created */
    @Transactional
    public int run(Instant now) {
        int created = 0;
        for (OutboundEvent event : outbound.sentBefore(now.minus(settings.confirmWithin()), LIMIT)) {
            if (!alerts.exists(AlertKind.UNCONFIRMED, event.getId())) {
                alerts.persist(IntegrationAlert.of(AlertKind.UNCONFIRMED, event,
                        "Sent " + event.getSentAt() + " and not confirmed by OmniaBrain", now));
                created++;
            }
        }
        for (OutboundEvent event : outbound.dead(LIMIT)) {
            if (!alerts.exists(AlertKind.DEAD, event.getId())) {
                alerts.persist(IntegrationAlert.of(AlertKind.DEAD, event, event.getLastError(), now));
                created++;
            }
        }
        if (created > 0) {
            Log.warnv("omniabrain.reconciliation.alerts created={0}", created);
        }
        return created;
    }
}
