package ai.motoria.notary.service;

import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.CaseEvent;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.repository.CaseEventRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.UUID;

/**
 * Appends to the log of the file (bitácora, add-modulo-notarios D9) in the caller's transaction. Details never carry
 * codes, identity numbers or document contents; views are logged once per person and window.
 */
@ApplicationScoped
public class CaseEventLog {

    @Inject
    CaseEventRepository eventRepository;

    @Inject
    NotaryCaseSettings settings;

    @Inject
    RequestOrigin origin;

    public void record(TransferRequest transfer, String actorId, String role, CaseAction action, String detail) {
        record(transfer.getId(), actorId, role, action, detail);
    }

    public void record(UUID transferId, String actorId, String role, CaseAction action, String detail) {
        eventRepository.persist(CaseEvent.of(transferId, actorId, role, action, detail, origin.ip(), Instant.now()));
    }

    public void recordView(TransferRequest transfer, String actorId, String role) {
        Instant now = Instant.now();
        if (!eventRepository.recent(transfer.getId(), actorId, CaseAction.VIEWED.name(),
                now.minus(settings.viewLogWindow()))) {
            eventRepository.persist(CaseEvent.of(transfer.getId(), actorId, role, CaseAction.VIEWED, null, origin.ip(),
                    now));
        }
    }
}
