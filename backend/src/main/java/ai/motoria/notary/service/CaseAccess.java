package ai.motoria.notary.service;

import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.domain.TransferRequest;
import ai.motoria.notary.exception.TransferErrorCodes;
import ai.motoria.notary.repository.NotaryApplicationRepository;
import ai.motoria.notary.repository.TransferRequestRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDate;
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

    @Inject
    NotaryApplicationRepository applications;

    @Inject
    NotarySettings settings;

    /** The caller as the assigned notary, approved and with their credentials in force. */
    public TransferRequest forNotary(UUID transferId) {
        UUID userId = currentUser.id();
        TransferRequest assigned = transferRepository.findByIdOptional(transferId)
                .filter(transfer -> transfer.isAssignedTo(userId))
                .orElseThrow(CaseAccess::notFound);
        requireNotaryInGoodStanding(userId);
        return assigned;
    }

    /**
     * A suspended notary or one with a lapsed credential keeps the NOTARY role in the realm (there is no Keycloak
     * admin client), so every notary entry point checks the application: 403 NOTARY_NOT_IN_GOOD_STANDING.
     */
    public void requireNotaryInGoodStanding(UUID userId) {
        LocalDate today = settings.today();
        boolean standing = applications.findByUser(userId).map(application -> application.inGoodStanding(today))
                .orElse(false);
        if (!standing) {
            throw new ForbiddenOperationException(TransferErrorCodes.NOTARY_NOT_IN_GOOD_STANDING,
                    "The notary is suspended or has a lapsed credential");
        }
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
