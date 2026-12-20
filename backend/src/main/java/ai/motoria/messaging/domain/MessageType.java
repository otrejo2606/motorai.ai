package ai.motoria.messaging.domain;

public enum MessageType {
    TEXT,
    /** Pre-approved template: the only kind Meta accepts outside the 24-hour window. */
    TEMPLATE,
    /** Reply to buttons or lists. */
    INTERACTIVE,
    /** Images, audio, locations...: stored without content; the assistant asks for text. */
    OTHER
}
