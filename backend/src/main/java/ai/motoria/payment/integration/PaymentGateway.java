package ai.motoria.payment.integration;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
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

    /** Asks the provider to return the money of a paid checkout. Must be safe to call again after a timeout. */
    RefundResult refund(String providerRef, BigDecimal amount, String currency);

    /** Checks the provider configuration at startup (only for the active provider); throws if it cannot work. */
    default void checkConfiguration() {
    }

    /**
     * Whether the checkout is reached with a signed form POST from the browser (for example CyberSource Secure
     * Acceptance) instead of a plain redirect: the portal asks {@link #hostedForm} for the fields and posts them.
     */
    default boolean usesHostedForm() {
        return false;
    }

    /** The signed fields of a form-POST checkout, built fresh for each attempt. Empty for redirect providers. */
    default Optional<HostedForm> hostedForm(HostedFormRequest request) {
        return Optional.empty();
    }

    /**
     * Reads the response the provider sends back through the payer's browser (receipt or cancel page). It only chooses
     * the page shown to the payer: the state of the charge changes only with a server-to-server event or a lookup.
     *
     * @return empty when the provider has no browser response or its signature does not verify
     */
    default Optional<BrowserReturn> parseBrowserReturn(Map<String, String> headers, byte[] body) {
        return Optional.empty();
    }

    /** Whether {@link #lookup} can ask the provider for the result of a pending charge (reconciliation). */
    default boolean reconcilable() {
        return false;
    }

    /**
     * Asks the provider whether a pending charge was paid (lost notification). Empty when nothing conclusive is known;
     * the event has the same id as the notification of the same payment, so it is processed only once.
     */
    default Optional<GatewayEvent> lookup(LookupRequest request) {
        return Optional.empty();
    }

    record CheckoutRequest(UUID chargeId, BigDecimal amount, String currency, String description, String returnUrl,
                           ai.motoria.common.domain.ChargePurpose purpose, UUID payerId) {

        public CheckoutRequest(UUID chargeId, BigDecimal amount, String currency, String description, String returnUrl) {
            this(chargeId, amount, currency, description, returnUrl, null, null);
        }
    }

    record Checkout(String providerRef, String url) {
    }

    /**
     * PAID and FAILED change the charge. NOTICE is a verified provider message that is only recorded (for example a
     * declined attempt that the payer can still retry on the hosted page, a payment held for review or a cancellation).
     */
    enum EventType { PAID, FAILED, NOTICE }

    record GatewayEvent(String eventId, EventType type, UUID chargeId, String providerRef, BigDecimal amount,
                        String currency) {
    }

    record RefundResult(boolean accepted, String detail) {
    }

    /** @param language language of the payer's portal ("es" or "en") */
    record HostedFormRequest(UUID chargeId, BigDecimal amount, String currency, String providerRef, String language) {
    }

    /** Where the browser posts and the fields (signed by Motoria) it posts, in order. */
    record HostedForm(String action, Map<String, String> fields) {
    }

    enum ReturnOutcome { APPROVED, DECLINED, REVIEW, CANCELLED, ERROR }

    record BrowserReturn(UUID chargeId, ReturnOutcome outcome) {
    }

    record LookupRequest(UUID chargeId, String providerRef, BigDecimal amount, String currency, Instant openedAt) {
    }

    class InvalidSignatureException extends RuntimeException {
        public InvalidSignatureException(String message) {
            super(message);
        }
    }
}
