package ai.motoria.assistedsale.domain;

/** Life of an assisted sale request (add-plan-maestro-comercial D6). */
public enum AssistedSaleStatus {
    /** The seller asked for the service and accepted the terms; Motoria has not taken it yet. */
    REQUESTED,
    /** Motoria accepted the service: it coordinates buyers, visits, offer and the notarial follow-up. */
    ACTIVE,
    /** Closing confirmed with the documented final price; the commission (possibly 0) is fixed. */
    CLOSED,
    /** Cancelled with a reason before the closing; nothing is charged. */
    CANCELLED;

    public boolean isOpen() {
        return this == REQUESTED || this == ACTIVE;
    }
}
