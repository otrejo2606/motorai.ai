package ai.motoria.financing.domain;

/** Life of a prequalification request (add-estudio-crediticio D5). Only the bank moves it to a decision. */
public enum CreditApplicationStatus {
    SENT,
    IN_REVIEW,
    PREAPPROVED,
    DECLINED,
    WITHDRAWN;

    public boolean isOpen() {
        return this == SENT || this == IN_REVIEW || this == PREAPPROVED;
    }
}
