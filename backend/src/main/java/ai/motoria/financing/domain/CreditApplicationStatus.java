package ai.motoria.financing.domain;

/**
 * Life of a prequalification request (add-estudio-crediticio D5, D11). Only the bank moves it to a decision, and it
 * reports the end: {@link #FORMALIZED} (with the amount disbursed and the date) or {@link #CANCELLED}.
 */
public enum CreditApplicationStatus {
    SENT,
    IN_REVIEW,
    PREAPPROVED,
    DECLINED,
    WITHDRAWN,
    FORMALIZED,
    CANCELLED;

    public boolean isOpen() {
        return this == SENT || this == IN_REVIEW || this == PREAPPROVED;
    }
}
