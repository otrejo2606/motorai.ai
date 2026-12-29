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

    /**
     * Asks the provider to return money of a paid checkout: all of it or a part. Must be safe to call again after a
     * timeout: {@link RefundRequest#key()} identifies one refund of the charge, so a repeated call must not return the
     * money twice and a later, different partial refund must not be taken for a repetition.
     */
    RefundResult refund(RefundRequest request);

    /**
     * Whether {@link #refund} is work on Motoria's own database (an outbox message, for example) and must run inside a
     * transaction. False for providers called over the network: their call runs outside any transaction.
     */
    default boolean refundsInTransaction() {
        return false;
    }

    /**
     * Whether the configuration reserves some purposes for this provider, beside the general one. Its configuration is
     * then checked at startup even if it is not the active provider.
     */
    default boolean dedicated() {
        return false;
    }

    /** Whether new charges of a purpose go through this provider instead of the active one. */
    default boolean takes(ai.motoria.common.domain.ChargePurpose purpose) {
        return false;
    }

    /** Checks the configuration at startup (active and dedicated providers); throws if the provider cannot work. */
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
                           ai.motoria.common.domain.ChargePurpose purpose, UUID payerId, Instant expiresAt) {

        public CheckoutRequest(UUID chargeId, BigDecimal amount, String currency, String description, String returnUrl) {
            this(chargeId, amount, currency, description, returnUrl, null, null, null);
        }
    }

    record Checkout(String providerRef, String url) {
    }

    /**
     * PAID and FAILED change the charge. NOTICE is a verified provider message that is only recorded (for example a
     * declined attempt that the payer can still retry on the hosted page, a payment held for review or a cancellation).
     */
    enum EventType { PAID, FAILED, NOTICE }

    /**
     * @param chargeId   null for a verified message about no charge of Motoria (a connection test): only recorded
     * @param invoiceKey key of the electronic receipt once the tax authority accepted it; null when not known
     */
    record GatewayEvent(String eventId, EventType type, UUID chargeId, String providerRef, BigDecimal amount,
                        String currency, String invoiceKey) {

        public GatewayEvent(String eventId, EventType type, UUID chargeId, String providerRef, BigDecimal amount,
                            String currency) {
            this(eventId, type, chargeId, providerRef, amount, currency, null);
        }
    }

    /**
     * @param waiting the provider took the request and confirms the refund later by its own means (a notification):
     *                it is not a failure and is never reported as retries exhausted
     */
    record RefundResult(boolean accepted, String detail, boolean waiting) {

        public RefundResult(boolean accepted, String detail) {
            this(accepted, detail, false);
        }
    }

    /**
     * One refund of a charge.
     *
     * @param providerRef     the provider's reference of the payment
     * @param amount          what this refund gives back
     * @param currency        currency of the money received
     * @param paidAmount      what the payer paid in total
     * @param alreadyRefunded what earlier refunds of the charge gave back
     * @param sequence        1 for the first refund of the charge, 2 for the second...; a retry keeps its number
     */
    record RefundRequest(UUID chargeId, String providerRef, BigDecimal amount, String currency, BigDecimal paidAmount,
                         BigDecimal alreadyRefunded, int sequence) {

        /** Identifies this refund before the provider: the same for every retry, different for each refund. */
        public String key() {
            return chargeId + "-r" + Math.max(1, sequence);
        }

        /** First refund of the charge: nothing was given back before. */
        public boolean first() {
            return sequence <= 1 && (alreadyRefunded == null || alreadyRefunded.signum() == 0);
        }

        /** The refund gives back everything that was paid: the provider may cancel the sale instead of crediting it. */
        public boolean whole() {
            return first() && paidAmount != null && amount != null && amount.compareTo(paidAmount) == 0;
        }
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
