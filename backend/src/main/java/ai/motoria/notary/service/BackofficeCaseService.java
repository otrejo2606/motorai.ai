package ai.motoria.notary.service;

import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.repository.CaseEventRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The backoffice reads any file and its log (add-modulo-notarios D11). The expense tariff is the one financing keeps
 * ({@code /admin/financing/transfer-tariffs}).
 */
@ApplicationScoped
public class BackofficeCaseService {

    @Inject
    CaseAccess access;

    @Inject
    CaseViews views;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseEventRepository eventRepository;

    @Transactional
    public CaseDetail get(UUID transferId) {
        TransferRequest transfer = access.forBackoffice(transferId);
        eventLog.recordView(transfer, access.callerKey(), CaseAccess.MOTORIA);
        return views.detail(transfer, CaseAccess.MOTORIA, access.callerId());
    }

    @Transactional
    public List<EventView> events(UUID transferId) {
        TransferRequest transfer = access.forBackoffice(transferId);
        return eventRepository.listByTransfer(transfer.getId(), 500).stream().map(event -> views.event(event, null))
                .toList();
    }
}
