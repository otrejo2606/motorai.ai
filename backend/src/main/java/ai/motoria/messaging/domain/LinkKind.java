package ai.motoria.messaging.domain;

/** Objects of other modules a conversation can point to (only ids and codes are stored). */
public enum LinkKind {
    VERIFICATION_ORDER,
    PARTNER_REQUEST,
    CLAIM
}
