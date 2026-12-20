package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Changes that the claims desk (OmniaBrain tickets) and OmniaBrain's reconciliation send back, implemented by the
 * coverage module. Each change is validated against the state machine of the case or reconciliation.
 */
public interface ExternalClaimDeskPort {

    /**
     * Applies a ticket status to the case {@code claimCode} (MOT-A-XXXXX).
     *
     * @throws IllegalStateException if the case cannot move to that status
     * @throws IllegalArgumentException if the status or the decision data are not valid
     * @throws java.util.NoSuchElementException if the case does not exist
     */
    void applyTicketStatus(String claimCode, String status, TicketDecision decision);

    /**
     * OmniaBrain confirmed a monthly reconciliation.
     *
     * @throws IllegalStateException if the reconciliation is not waiting for an answer
     * @throws java.util.NoSuchElementException if it does not exist
     */
    void reconciliationConfirmed(UUID reconciliationId, String note);

    record TicketDecision(String note, String clause, BigDecimal authorizedAmount, BigDecimal deductible,
                          String workshop, String preexistingAuthorization) {
    }
}
