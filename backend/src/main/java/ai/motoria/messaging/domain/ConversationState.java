package ai.motoria.messaging.domain;

/** Who answers the conversation (add-whatsapp-asistente, design D4). */
public enum ConversationState {
    /** The assistant answers. */
    BOT,
    /** An operator of the backoffice answers; the assistant stays silent. */
    HUMAN,
    /** Closed by an operator; a new message from the customer opens it again with the assistant. */
    CLOSED
}
