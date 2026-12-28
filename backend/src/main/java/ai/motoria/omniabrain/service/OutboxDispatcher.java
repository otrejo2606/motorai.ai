package ai.motoria.omniabrain.service;

import ai.motoria.omniabrain.domain.AlertKind;
import ai.motoria.omniabrain.domain.IntegrationAlert;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.domain.OutboundStatus;
import ai.motoria.omniabrain.integration.OmniaBrainTransport;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import io.quarkus.logging.Log;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Sends the outbox to OmniaBrain (design D7): claims due events (skipping those another node holds), sends each in its
 * own transaction and retries failures with growing wait (base·2^(n-1), capped) until the maximum number of attempts;
 * then the event is DEAD and an alert appears in the backoffice.
 */
@ApplicationScoped
public class OutboxDispatcher {

    static final Duration CLAIM = Duration.ofMinutes(2);

    @Inject
    OutboundEventRepository repository;

    @Inject
    IntegrationAlertRepository alerts;

    @Inject
    OmniaBrainTransports transports;

    @Inject
    OmniaBrainSettings settings;

    @Inject
    IntegrationLog log;

    @Scheduled(every = "{motoria.omniabrain.outbox.every:15s}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
    void run() {
        if (!settings.jobsEnabled()) {
            return;
        }
        dispatchDue();
    }

    /** @return events handled in this pass */
    public int dispatchDue() {
        List<UUID> ids = claim(Instant.now());
        int handled = 0;
        for (UUID id : ids) {
            try {
                if (dispatch(id)) {
                    handled++;
                }
            } catch (RuntimeException exception) {
                Log.errorv("omniabrain.outbox.dispatch.error event={0} error={1}", id,
                        exception.getClass().getSimpleName());
            }
        }
        return handled;
    }

    @Transactional
    List<UUID> claim(Instant now) {
        List<UUID> ids = repository.dueIds(now, settings.batch());
        for (UUID id : ids) {
            repository.findByIdOptional(id).ifPresent(event -> event.lock(now.plus(CLAIM)));
        }
        return ids;
    }

    /** Sends one event. */
    @Transactional
    public boolean dispatch(UUID id) {
        OutboundEvent event = repository.lock(id).orElse(null);
        if (event == null || !event.getStatus().awaitsDispatch()) {
            return false;
        }
        Instant now = Instant.now();
        OmniaBrainTransport transport = transports.active();
        if (transport.manual()) {
            event.keepManual(now);
            return true;
        }
        try {
            OmniaBrainTransport.Delivery delivery = transport.deliver(new OmniaBrainTransport.OutboundMessage(
                    event.getId(), event.getEventType(), event.getSchemaVersion(), event.getIdempotencyKey(),
                    event.getOccurredAt(), event.getPayloadJson()));
            event.delivered(delivery.externalRef(), delivery.confirmed(), now);
        } catch (OmniaBrainTransport.TransportException exception) {
            event.failed(exception.getMessage(), exception.permanent(), settings.maxAttempts(), settings.backoffBase(),
                    settings.backoffMax(), now);
            if (event.getStatus() == OutboundStatus.DEAD && !alerts.exists(AlertKind.DEAD, event.getId())) {
                alerts.persist(IntegrationAlert.of(AlertKind.DEAD, event, event.getLastError(), now));
            }
            Log.warnv("omniabrain.outbox.failed event={0} type={1} attempts={2} status={3}", event.getId(),
                    event.getEventType(), event.getAttempts(), event.getStatus());
        }
        log.record(LogDirection.OUTBOUND, event.getEventType(), event.getId().toString(), event.getReference(),
                event.getStatus().name(), event.getLastError());
        return true;
    }
}
