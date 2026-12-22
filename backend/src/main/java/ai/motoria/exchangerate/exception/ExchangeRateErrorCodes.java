package ai.motoria.exchangerate.exception;

/** Stable error codes of the daily exchange rate (add-tipo-cambio-bccr). */
public final class ExchangeRateErrorCodes {

    /** A manual rate out of the plausible range, with buy above sell, or for a date too far in the future. */
    public static final String FX_RATE_INVALID = "FX_RATE_INVALID";

    private ExchangeRateErrorCodes() {
    }
}
