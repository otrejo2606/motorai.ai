package ai.motoria.messaging.domain;

/**
 * Delivery status. Meta may deliver the status updates out of order, so a status only moves forward
 * (SENT, DELIVERED, READ); FAILED can follow any outbound status except READ.
 */
public enum MessageStatus {
    RECEIVED(0),
    QUEUED(1),
    SENT(2),
    DELIVERED(3),
    READ(4),
    FAILED(5);

    private final int rank;

    MessageStatus(int rank) {
        this.rank = rank;
    }

    /** Whether an outbound message in this status may move to {@code next}. */
    public boolean canMoveTo(MessageStatus next) {
        if (this == RECEIVED || next == RECEIVED || next == QUEUED || this == FAILED) {
            return false;
        }
        if (next == FAILED) {
            return this != READ;
        }
        return next.rank > rank;
    }
}
