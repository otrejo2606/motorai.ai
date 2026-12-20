package ai.motoria.coverage.integration;

import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.ClaimStatus;

import java.util.UUID;

/**
 * Service desk that operates the claims (add-respaldo-aliados, design D10). The target is OmniaBrain (ticket with the
 * reference «MOT-A-XXXXX», signed webhooks both ways, idempotency and retries — task 1.8, pending its integration
 * documentation, owner gate 0.6). Until then {@link ManualOperationsDesk} is used: the operator opens the ticket and
 * updates the status in Motoria's backoffice.
 */
public interface OperationsDeskPort {

    /** Minimum data of a case (design D8). */
    record ClaimTicket(UUID claimId, String code, String contractNumber, ClaimComponent component, ClaimStatus status,
                       boolean preexisting) {
    }

    void claimOpened(ClaimTicket ticket);

    void claimUpdated(ClaimTicket ticket);
}
