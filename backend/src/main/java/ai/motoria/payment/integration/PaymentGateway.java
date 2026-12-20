package ai.motoria.payment.integration;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * A payment provider. Adapters for real providers are added once the owner signs the contract (add-cobros-motoria gate
 * 0.2); the sandbox adapter only exists for development and tests and is refused in production.
 */
public interface PaymentGateway {

    /** Stable name used in the webhook path and stored on each charge. */
    String name();

    /** Creates the hosted checkout: the payer enters card or SINPE data on the provider's page, never on Motoria's. */
    Checkout createCheckout(CheckoutRequest request);

    /**
     * Verifies the signature of a webhook and reads it.
     *
     * @throws InvalidSignatureException if the signature does not verify; nothing is processed
     */
    GatewayEvent parseWebhook(Map<String, String> headers, byte[] body);

    /**
     * Whether the payer may simulate the payment from the portal: the development sandbox and the OmniaBrain
     * simulator (demo). Never true for a real provider.
     */
    default boolean simulated() {
        return false;
    }

    /** Asks the provider to return the money of a paid checkout. */
    RefundResult refund(String providerRef, BigDecimal amount, String currency);

    record CheckoutRequest(UUID chargeId, BigDecimal amount, String currency, String description, String returnUrl,
                           ai.motoria.common.domain.ChargePurpose purpose, UUID payerId) {

        public CheckoutRequest(UUID chargeId, BigDecimal amount, String currency, String description, String returnUrl) {
            this(chargeId, amount, currency, description, returnUrl, null, null);
        }
    }

    record Checkout(String providerRef, String url) {
    }

    enum EventType { PAID, FAILED }

    record GatewayEvent(String eventId, EventType type, UUID chargeId, String providerRef, BigDecimal amount,
                        String currency) {
    }

    record RefundResult(boolean accepted, String detail) {
    }

    class InvalidSignatureException extends RuntimeException {
        public InvalidSignatureException(String message) {
            super(message);
        }
    }
}
