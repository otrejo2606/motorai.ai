package ai.motoria.exchangerate.integration;

/**
 * The provider could not be read. The message is safe to log and to show in the backoffice: it never carries the
 * request URL, the e-mail nor the token (the cause is not kept for that reason).
 */
public class ExchangeRateSourceException extends RuntimeException {

    private final boolean retryable;

    public ExchangeRateSourceException(String message, boolean retryable) {
        super(message, null, false, false);
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
