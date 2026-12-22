package ai.motoria.parts.domain;

/**
 * Payment of an order (add-marketplace-accesorios): ONLINE through the payment module (default, Motoria collects as the
 * merchant) or IN_STORE, only when the store turned that option on.
 */
public enum PaymentMode {
    IN_STORE,
    ONLINE
}
