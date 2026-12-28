package ai.motoria.messaging.integration;

/** The gateway refused or could not send a message. The code is Meta's error code when there is one. */
public class WhatsAppSendException extends RuntimeException {

    private final String code;

    public WhatsAppSendException(String code, String message) {
        super(message);
        this.code = code;
    }

    public WhatsAppSendException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String code() {
        return code;
    }
}
