package ai.motoria.coverage.domain;

import java.time.Instant;

/**
 * Whether an event is attributed to Motoria (design D6): within the window of the request, the buyer is not a
 * documented prior customer of the partner, the request is not a duplicate, and the agreement is payable.
 */
public final class AttributionPolicy {

    public enum Reason {
        OUTSIDE_WINDOW,
        PRIOR_CUSTOMER,
        DUPLICATE,
        NO_AGREEMENT,
        COMPLIANCE_PENDING,
        /** The bank reported the buyer's loan with insurance included, and there is no evidence this one is another. */
        LOAN_INCLUDES_INSURANCE
    }

    public record Decision(boolean attributable, Reason reason) {

        static Decision yes() {
            return new Decision(true, null);
        }

        static Decision no(Reason reason) {
            return new Decision(false, reason);
        }
    }

    private AttributionPolicy() {
    }

    /**
     * @param agreement the agreement recorded on the request; null when the partner had none
     */
    public static Decision evaluate(Instant attributionUntil, Instant occurredAt, boolean priorCustomer,
                                    boolean duplicate, Agreement agreement) {
        return evaluate(attributionUntil, occurredAt, priorCustomer, duplicate, false, agreement);
    }

    /**
     * @param loanInsuranceWithoutEvidence the buyer's loan for the same car already includes insurance (reported by the
     *                                     bank, add-estudio-crediticio D14) and nobody recorded evidence that this
     *                                     policy is a different one
     */
    public static Decision evaluate(Instant attributionUntil, Instant occurredAt, boolean priorCustomer,
                                    boolean duplicate, boolean loanInsuranceWithoutEvidence, Agreement agreement) {
        if (duplicate) {
            return Decision.no(Reason.DUPLICATE);
        }
        if (priorCustomer) {
            return Decision.no(Reason.PRIOR_CUSTOMER);
        }
        if (loanInsuranceWithoutEvidence) {
            return Decision.no(Reason.LOAN_INCLUDES_INSURANCE);
        }
        if (attributionUntil == null || occurredAt == null || occurredAt.isAfter(attributionUntil)) {
            return Decision.no(Reason.OUTSIDE_WINDOW);
        }
        if (agreement == null || !agreement.inForceAt(occurredAt)) {
            return Decision.no(Reason.NO_AGREEMENT);
        }
        if (!agreement.payableAt(occurredAt)) {
            return Decision.no(Reason.COMPLIANCE_PENDING);
        }
        return Decision.yes();
    }
}
