package ai.motoria.omniabrain.service;

import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.omniabrain.domain.IntegrationLogEntry;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.repository.IntegrationLogRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;

/** Writes the integration log (bitácora). Never personal data. */
@ApplicationScoped
public class IntegrationLog {

    @Inject
    IntegrationLogRepository repository;

    /** In the caller's transaction: the entry commits with the change it describes. */
    @Transactional
    public void record(LogDirection direction, String eventType, String eventId, String reference, String outcome,
                       String detail) {
        repository.persist(IntegrationLogEntry.of(direction, eventType, eventId, reference, outcome, detail,
                AuditSubject.current(), Instant.now()));
    }

    /** In its own transaction: for rejections, whose own transaction is rolled back. */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void recordSeparately(LogDirection direction, String eventType, String eventId, String reference,
                                 String outcome, String detail) {
        record(direction, eventType, eventId, reference, outcome, detail);
    }
}
