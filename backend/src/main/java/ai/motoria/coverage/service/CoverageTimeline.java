package ai.motoria.coverage.service;

import ai.motoria.common.persistence.AuditSubject;
import ai.motoria.coverage.domain.CoverageEvent;
import ai.motoria.coverage.repository.CoverageEventRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.UUID;

/** Writes the timeline of requests and claims and the log of data sent to partners (Ley 8968). */
@ApplicationScoped
public class CoverageTimeline {

    @Inject
    CoverageEventRepository repository;

    public void status(CoverageEvent.Subject subject, UUID id, Object from, Object to, String note, Instant at) {
        repository.persist(CoverageEvent.status(subject, id, from == null ? null : from.toString(),
                to == null ? null : to.toString(), note, AuditSubject.current(), at));
    }

    public void dataSent(CoverageEvent.Subject subject, UUID id, String recipient, String what, Instant at) {
        repository.persist(CoverageEvent.dataSent(subject, id, recipient, what, AuditSubject.current(), at));
    }

    public void note(CoverageEvent.Subject subject, UUID id, CoverageEvent.Kind kind, String note, Instant at) {
        repository.persist(CoverageEvent.of(subject, id, kind, note, AuditSubject.current(), at));
    }
}
