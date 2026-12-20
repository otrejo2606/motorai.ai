package ai.motoria.omniabrain.domain;

/**
 * Life of an outbound event (design D7). PENDING and FAILED wait for the dispatcher; SENT was accepted by OmniaBrain and
 * waits for its confirmation; CONFIRMED is final. DEAD ran out of attempts (or was refused for good) and needs an
 * operator. MANUAL: the manual adapter sends nothing; the operator loads it in OmniaBrain and marks it handled.
 */
public enum OutboundStatus {
    PENDING,
    MANUAL,
    SENT,
    CONFIRMED,
    FAILED,
    DEAD;

    public boolean awaitsDispatch() {
        return this == PENDING || this == FAILED;
    }
}
