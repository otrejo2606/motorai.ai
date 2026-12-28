package ai.motoria.coverage.service;

import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ExternalClaimDeskPort;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.ReconciliationStatus;
import ai.motoria.coverage.dto.CoverageRequests;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.UUID;

/**
 * Changes coming back from OmniaBrain (add-integracion-omniabrain D5 and D6): a ticket status applied to its case and
 * the confirmation of a monthly reconciliation. Both go through the same state machines as the backoffice.
 */
@ApplicationScoped
public class OmniaBrainClaimDeskAdapter implements ExternalClaimDeskPort {

    @Inject
    ClaimService claims;

    @Inject
    ReconciliationService reconciliations;

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void applyTicketStatus(String claimCode, String status, TicketDecision decision) {
        ClaimStatus to;
        try {
            to = ClaimStatus.valueOf(status.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IllegalArgumentException("Unknown claim status " + status);
        }
        TicketDecision data = decision == null ? new TicketDecision(null, null, null, null, null, null) : decision;
        try {
            claims.applyFromDesk(claimCode, new CoverageRequests.MoveClaim(to, data.note(), data.clause(),
                    data.authorizedAmount(), data.deductible(), data.workshop(), data.preexistingAuthorization()));
        } catch (InvalidStateException exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reconciliationConfirmed(UUID reconciliationId, String note) {
        try {
            reconciliations.move(reconciliationId, ReconciliationStatus.CONFIRMED,
                    note == null || note.isBlank() ? "Confirmada por OmniaBrain" : note);
        } catch (NotFoundException exception) {
            throw new NoSuchElementException(exception.getMessage());
        } catch (InvalidStateException exception) {
            throw new IllegalStateException(exception.getMessage(), exception);
        }
    }
}
