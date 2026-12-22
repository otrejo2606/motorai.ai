package ai.motoria.notary.service;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.TransferRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Who may open a notarial file (add-modulo-notarios D10): its two parties, the assigned notary and the backoffice.
 * Anyone else gets the same 404 as a missing file (no IDOR oracle).
 */
@ApplicationScoped
public class CaseAccess {

    public static final String SELLER = "SELLER";
    public static final String BUYER = "BUYER";
    public static final String NOTARY = "NOTARY";
    public static final String MOTORIA = "MOTORIA";

    @Inject
    TransferRequestRepository transferRepository;

    @Inject
    CurrentUser currentUser;

    /** The caller as the assigned notary. */
    public TransferRequest forNotary(UUID transferId) {
        UUID userId = currentUser.id();
        return transferRepository.findByIdOptional(transferId)
                .filter(transfer -> transfer.isAssignedTo(userId))
                .orElseThrow(CaseAccess::notFound);
    }

    /** The caller as a party (buyer or seller). */
    public TransferRequest forParty(UUID transferId) {
        UUID userId = currentUser.id();
        return transferRepository.findByIdOptional(transferId)
                .filter(transfer -> transfer.partyOf(userId) != null)
                .orElseThrow(CaseAccess::notFound);
    }

    public TransferRequest forBackoffice(UUID transferId) {
        return transferRepository.findByIdOptional(transferId).orElseThrow(CaseAccess::notFound);
    }

    public TransferParty partyOfCaller(TransferRequest transfer) {
        return transfer.partyOf(currentUser.id());
    }

    public UUID callerId() {
        return currentUser.id();
    }

    public String callerKey() {
        return currentUser.id().toString();
    }

    static NotFoundException notFound() {
        return new NotFoundException(TransferErrorCodes.TRANSFER_NOT_FOUND, "Transfer not found");
    }
}
