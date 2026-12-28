package ai.motoria.payment.integration.cybersource;

import ai.motoria.payment.integration.PaymentGateway.EventType;
import ai.motoria.payment.integration.PaymentGateway.ReturnOutcome;

import java.util.Optional;

/**
 * Values of the Secure Acceptance {@code decision} response field and what Motoria does with each (Secure
 * Acceptance Hosted Checkout guide, «Types of Notifications» and «Reason Codes»).
 * <ul>
 *   <li>ACCEPT (reason codes 100, 110): the payment went through: the charge is paid if amount and currency match.</li>
 *   <li>DECLINE: this attempt was declined; the payer may retry on the hosted page (retry limit of the profile) or
 *       from the portal while the charge is pending. Recorded only.</li>
 *   <li>REVIEW: the authorization was declined or held (AVS, CVN, Decision Manager) although a capture might still be
 *       possible; it is never treated as paid. Recorded only: if it is accepted later in the Business Center the
 *       reconciliation finds the settled payment.</li>
 *   <li>ERROR: access denied, page not found or internal error. Recorded only.</li>
 *   <li>CANCEL: the payer cancelled on the hosted page. Recorded only; the charge stays pending until it expires.</li>
 * </ul>
 */
public enum CybersourceDecision {
    ACCEPT(EventType.PAID, ReturnOutcome.APPROVED),
    DECLINE(EventType.NOTICE, ReturnOutcome.DECLINED),
    REVIEW(EventType.NOTICE, ReturnOutcome.REVIEW),
    ERROR(EventType.NOTICE, ReturnOutcome.ERROR),
    CANCEL(EventType.NOTICE, ReturnOutcome.CANCELLED);

    private final EventType eventType;
    private final ReturnOutcome outcome;

    CybersourceDecision(EventType eventType, ReturnOutcome outcome) {
        this.eventType = eventType;
        this.outcome = outcome;
    }

    public EventType eventType() {
        return eventType;
    }

    public ReturnOutcome outcome() {
        return outcome;
    }

    /** Unknown values (CyberSource may add some) are not guessed: the response is rejected as unreadable. */
    public static Optional<CybersourceDecision> of(String value) {
        if (value == null) {
            return Optional.empty();
        }
        for (CybersourceDecision decision : values()) {
            if (decision.name().equals(value.trim())) {
                return Optional.of(decision);
            }
        }
        return Optional.empty();
    }
}
