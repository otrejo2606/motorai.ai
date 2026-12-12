package ai.motoria.payment.exception;

/** Stable error codes of the payment module (the frontend translates them). */
public final class PaymentErrorCodes {

    public static final String PAYMENT_NOT_AVAILABLE = "PAYMENT_NOT_AVAILABLE";
    public static final String PAYMENT_PROVIDER_UNAVAILABLE = "PAYMENT_PROVIDER_UNAVAILABLE";
    public static final String PAYMENT_CHARGE_NOT_FOUND = "PAYMENT_CHARGE_NOT_FOUND";
    public static final String PAYMENT_CHARGE_INVALID_STATE = "PAYMENT_CHARGE_INVALID_STATE";
    public static final String PAYMENT_CHARGE_ALREADY_OPEN = "PAYMENT_CHARGE_ALREADY_OPEN";
    public static final String PAYMENT_WEBHOOK_REJECTED = "PAYMENT_WEBHOOK_REJECTED";
    public static final String PAYMENT_ACCESS_DENIED = "PAYMENT_ACCESS_DENIED";

    private PaymentErrorCodes() {
    }
}
