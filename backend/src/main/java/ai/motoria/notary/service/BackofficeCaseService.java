package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.repository.CaseEventRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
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

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    CaseFeesService feesService;

    @Inject
    NotaryCaseService notaryCaseService;

    @Inject
    CaseNotifier notifier;

    /**
     * Fees agreed outside the range of the tariff: approved, the parties can pay; rejected, the fees go back to the
     * tariff and, as with any change of the amounts, the acceptances stop counting.
     */
    @Audited
    @Transactional
    public CaseDetail reviewFees(UUID transferId, boolean approve, String reason) {
        TransferRequest transfer = access.forBackoffice(transferId);
        transferRepository.lockForUpdate(transfer);
        Instant now = Instant.now();
        transfer.reviewFees(approve, reason, access.callerKey(), now);
        eventLog.record(transfer, access.callerKey(), CaseAccess.MOTORIA, CaseAction.FEES_REVIEWED,
                (approve ? "Honorarios aprobados" : "Honorarios rechazados: " + transfer.getFeeReviewNote()));
        if (!approve) {
            notaryCaseService.invalidateAcceptances(transfer, access.callerKey(), CaseAccess.MOTORIA, now);
            notifier.notary(transfer, "Honorarios rechazados " + transfer.getCaseNumber(),
                    "Motoria no aprobó los honorarios fuera del arancel. Motivo: " + transfer.getFeeReviewNote());
        }
        return views.detail(transfer, CaseAccess.MOTORIA, access.callerId());
    }

    /** The notary fees a cancelled file held: to the notary (work done) or back to the payer. */
    @Audited
    @Transactional
    public CaseDetail decideHeldFees(UUID transferId, UUID feeChargeId, boolean toNotary, String reason) {
        TransferRequest transfer = access.forBackoffice(transferId);
        transferRepository.lockForUpdate(transfer);
        feesService.decideHeld(transfer, feeChargeId, toNotary, reason, access.callerKey());
        return views.detail(transfer, CaseAccess.MOTORIA, access.callerId());
    }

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
