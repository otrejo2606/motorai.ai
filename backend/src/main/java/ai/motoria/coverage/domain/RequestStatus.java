package ai.motoria.coverage.domain;

/**
 * Every status a partner request can have. Which ones a product uses, and how it moves between them, is decided by
 * {@link ProductFlow} (design D3): each product has its own strict state machine.
 */
public enum RequestStatus {
    REQUESTED,
    SENT,
    QUOTED,
    ACCEPTED,
    ISSUED,
    ELIGIBILITY_CHECK,
    OFFERED,
    ACTIVE,
    IN_REVIEW,
    PREAPPROVED,
    DISBURSED,
    DECLINED_BY_PARTNER,
    DECLINED_BY_BUYER,
    EXPIRED,
    CANCELLED;

    /** The request reached what the buyer asked for: a policy, an active warranty or a disbursed loan. */
    public boolean isCovered() {
        return this == ISSUED || this == ACTIVE || this == DISBURSED;
    }

    public boolean isExit() {
        return this == DECLINED_BY_PARTNER || this == DECLINED_BY_BUYER || this == EXPIRED || this == CANCELLED;
    }

    /** Still in course (counts for the one-open-request rule). */
    public boolean isOpen() {
        return !isCovered() && !isExit();
    }
}
