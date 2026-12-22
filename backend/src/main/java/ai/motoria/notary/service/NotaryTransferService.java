package ai.motoria.notary.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferRequestRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Notary portal: the transfers assigned to the notary and the state changes the notary may make
 * (add-citas-y-compraventa, design D7). A transfer assigned to someone else answers 404.
 */
@ApplicationScoped
public class NotaryTransferService {

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    TransferViews views;

    @Inject
    NotarySettings settings;

    @Inject
    CurrentUser currentUser;

    @Inject
    CaseAccess access;

    @Transactional
    public PageResponse<TransferResponse> assigned(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 50);
        access.requireNotaryInGoodStanding(currentUser.id());
        PanacheQuery<TransferRequest> query = transferRepository.pageByNotary(currentUser.id(), safePage, safeSize);
        return new PageResponse<>(views.forNotary(query.list()), safePage, safeSize, query.count());
    }

    @Transactional
    public TransferResponse get(UUID transferId) {
        return views.forNotary(findAssigned(transferId));
    }

    @Audited
    @Transactional
    public TransferResponse advance(UUID transferId, TransferStatus target, Instant scheduledAt, String note) {
        TransferRequest transfer = findAssigned(transferId);
        transfer.advance(target, scheduledAt, note, settings.transferConsentVersion(), currentUser.id().toString(),
                Instant.now());
        return views.forNotary(transfer);
    }

    private TransferRequest findAssigned(UUID transferId) {
        UUID notaryUserId = currentUser.id();
        TransferRequest assigned = transferRepository.findByIdOptional(transferId)
                .filter(transfer -> transfer.isAssignedTo(notaryUserId))
                .orElseThrow(() -> new NotFoundException(TransferErrorCodes.TRANSFER_NOT_FOUND, "Transfer not found"));
        access.requireNotaryInGoodStanding(notaryUserId);
        return assigned;
    }
}
