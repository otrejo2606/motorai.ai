package ai.motoria.promotion.integration;

/**
 * The network refused or could not take the post. The message is safe to store and show: no tokens.
 */
public class SocialPublishException extends RuntimeException {

    public SocialPublishException(String message) {
        super(message);
    }

    public SocialPublishException(String message, Throwable cause) {
        super(message, cause);
    }
}
