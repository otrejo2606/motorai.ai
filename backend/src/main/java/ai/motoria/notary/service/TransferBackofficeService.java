package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.NotaryApplication;
import ai.motoria.notary.domain.CaseAction;
import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.AssignableNotaryResponse;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.event.NotaryEventProducer;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Backoffice tray of transfers (add-citas-y-compraventa, design D7): the operator (BACKOFFICE or ADMIN) assigns an
 * allied notary that is assignable today (ACTIVE, every required credential verified and in force, policy included) and
 * may cancel with a reason.
 */
@ApplicationScoped
public class TransferBackofficeService {

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    NotaryApplicationRepository applicationRepository;

    @Inject
    TransferViews views;

    @Inject
    NotaryEventProducer events;

    @Inject
    NotarySettings settings;

    @Inject
    CurrentUser currentUser;

    @Inject
    DraftService draftService;

    @Inject
    CaseEventLog eventLog;

    @Inject
    CaseFeesService caseFees;

    @Inject
    CaseParties caseParties;

    /**
     * @param status null lists the open ones (not registered nor cancelled), the oldest change first
     */
    @Transactional
    public PageResponse<TransferResponse> list(TransferStatus status, int page, int size) {
        return list(status, null, page, size);
    }

    /**
     * @param origin null lists every origin; EXTERNAL only the files the notaries opened for vehicles that were not
     *               sold through Motoria (add-tramite-notarial-externo)
     */
    @Transactional
    public PageResponse<TransferResponse> list(TransferStatus status, TransferOrigin origin, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Set<TransferStatus> statuses = status == null ? TransferStatus.OPEN : EnumSet.of(status);
        PanacheQuery<TransferRequest> query = origin == null
                ? transferRepository.pageByStatuses(statuses, safePage, safeSize)
                : transferRepository.pageByStatusesAndOrigin(statuses, origin, safePage, safeSize);
        return new PageResponse<>(views.forBackoffice(query.list()), safePage, safeSize, query.count());
    }

    /** Only the notaries that can take a transfer today; a notary who is a party of it is left out. */
    @Transactional
    public List<AssignableNotaryResponse> assignableNotaries(UUID transferId) {
        TransferRequest transfer = find(transferId);
        if (transfer.isExternal()) {
            // The parties chose their notary outside Motoria: nobody else can take the file.
            return List.of();
        }
        LocalDate today = settings.today();
        return transferRepository.listActiveNotaries(transfer.getCountryCode()).stream()
                .filter(application -> application.isAssignable(today))
                .filter(application -> transfer.partyOf(application.getUserId()) == null)
                .map(application -> new AssignableNotaryResponse(application.getId(), application.getFullName(),
                        application.getOfficeName(), application.getOfficeProvince()))
                .toList();
    }

    @Audited
    @Transactional
    public TransferResponse assign(UUID transferId, UUID notaryApplicationId) {
        TransferRequest transfer = find(transferId);
        transferRepository.lockForUpdate(transfer);
        NotaryApplication notary = applicationRepository.findByIdOptional(notaryApplicationId)
                .filter(application -> application.getCountryCode().equals(transfer.getCountryCode()))
                .filter(application -> application.isAssignable(settings.today()))
                .filter(application -> transfer.partyOf(application.getUserId()) == null)
                .orElseThrow(() -> new BusinessRuleException(TransferErrorCodes.TRANSFER_NOTARY_NOT_ASSIGNABLE,
                        "The notary cannot take transfers: habilitation or policy not in force"));
        boolean reassigned = transfer.getNotaryUserId() != null;
        Instant now = Instant.now();
        transfer.assignNotary(notary.getId(), notary.getUserId(), actor(), now);
        if (transfer.getCaseNumber() == null) {
            transfer.numberCase(transferRepository.nextCaseNumber(settings.today().getYear()));
        }
        if (reassigned) {
            // add-modulo-notarios: the new notary must send the draft again; earlier acceptances stop counting.
            draftService.invalidateAll(transfer, now);
            eventLog.record(transfer, actor(), CaseAccess.MOTORIA, CaseAction.NOTARY_REASSIGNED, notary.getFullName());
        }
        events.transferAssigned(transfer);
        return views.forBackoffice(transfer);
    }

    @Audited
    @Transactional
    public TransferResponse cancel(UUID transferId, String reason) {
        TransferRequest transfer = find(transferId);
        transferRepository.lockForUpdate(transfer);
        transfer.cancel(reason, true, actor(), Instant.now());
        caseFees.refundOnCancel(transfer, actor(), CaseAccess.MOTORIA);
        if (transfer.isExternal()) {
            caseParties.forgetUnlinked(transfer);
        }
        return views.forBackoffice(transfer);
    }

    private TransferRequest find(UUID transferId) {
        return transferRepository.findByIdOptional(transferId)
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.TRANSFER_NOT_FOUND, "Transfer not found"));
    }

    private String actor() {
        return currentUser.id().toString();
    }
}
