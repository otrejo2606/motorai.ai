package ai.motoria.messaging.domain;

public enum MessageAuthor {
    CUSTOMER,
    BOT,
    OPERATOR,
    /** Proactive notices (templates) sent by the platform. */
    SYSTEM
}
