package ai.motoria.payment.integration.cybersource;

import ai.motoria.payment.integration.PaymentGateway;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * CyberSource as a payment provider (add-pagos-cybersource), selected with {@code motoria.payment.provider=cybersource}.
 * <ol>
 *   <li>{@link #createCheckout}: picks the profile for the currency; the checkout page is the portal's charge page,
 *       which asks for the signed fields and posts them to Secure Acceptance (card data never reaches Motoria).</li>
 *   <li>{@link #hostedForm}: Secure Acceptance «sale» fields signed with HMAC-SHA256, fresh {@code transaction_uuid}
 *       and {@code signed_date_time} for each attempt, {@code reference_number} = charge id.</li>
 *   <li>{@link #parseWebhook}: the merchant POST notification, verified by signature before anything is read.</li>
 *   <li>{@link #lookup} and {@link #refund}: REST API (Transaction Search, void, refund).</li>
 * </ol>
 * Provider reference: {@code <profile logical id>:<charge id>} until paid, then {@code ...:<transaction id>}.
 */
@ApplicationScoped
public class CybersourcePaymentGateway implements PaymentGateway {

    public static final String NAME = "cybersource";
    static final DateTimeFormatter SIGNED_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
            .withZone(java.time.ZoneOffset.UTC);
    static final String SALE = "sale";

    @Inject
    Config config;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "motoria.payment.checkout-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    private volatile CybersourceSettings settings;
    private volatile CybersourceRestClient rest;
    Clock clock = Clock.systemUTC();

    public CybersourcePaymentGateway() {
    }

    /** For tests: explicit settings and REST client. */
    public CybersourcePaymentGateway(CybersourceSettings settings, CybersourceRestClient rest, String portalBaseUrl,
                                     Clock clock) {
        this.settings = settings;
        this.rest = rest;
        this.portalBaseUrl = portalBaseUrl;
        this.clock = clock;
    }

    @Override
    public String name() {
        return NAME;
    }

    CybersourceSettings settings() {
        CybersourceSettings current = settings;
        if (current == null) {
            synchronized (this) {
                if (settings == null) {
                    settings = CybersourceSettings.read(config, portalBaseUrl);
                }
                current = settings;
            }
        }
        return current;
    }

    CybersourceRestClient rest() {
        CybersourceRestClient current = rest;
        if (current == null) {
            synchronized (this) {
                if (rest == null) {
                    CybersourceSettings values = settings();
                    rest = new CybersourceRestClient(HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(10)).build(), objectMapper, values, clock);
                }
                current = rest;
            }
        }
        return current;
    }

    @Override
    public void checkConfiguration() {
        List<String> problems = settings().problems();
        if (!problems.isEmpty()) {
            throw new IllegalStateException("CyberSource is not configured: " + String.join("; ", problems));
        }
        if (CybersourceSettings.TEST.equals(settings().environment())) {
            Log.warn("CyberSource runs against its TEST environment: no real money moves.");
        }
    }

    @Override
    public boolean usesHostedForm() {
        return true;
    }

    @Override
    public boolean reconcilable() {
        return true;
    }

    @Override
    public Checkout createCheckout(CheckoutRequest request) {
        CybersourceProfile profile = settings().forNewCharge(request.currency())
                .orElseThrow(() -> new IllegalStateException("No CyberSource profile takes " + request.currency()));
        // Validated now so a charge that CyberSource could not take is never opened.
        CybersourceAmounts.format(request.amount(), request.currency());
        return new Checkout(profile.logicalId() + ":" + request.chargeId(),
                portalBaseUrl.replaceAll("/+$", "") + "/payments/" + request.chargeId());
    }

    @Override
    public Optional<HostedForm> hostedForm(HostedFormRequest request) {
        Reference reference = Reference.parse(request.providerRef())
                .filter(parsed -> parsed.chargeId().equals(request.chargeId()))
                .orElseThrow(() -> new IllegalStateException("Not a CyberSource charge"));
        CybersourceProfile profile = settings().byLogicalId(reference.profile())
                .orElseThrow(() -> new IllegalStateException("Profile " + reference.profile() + " is not configured"));
        CybersourceSettings values = settings();
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("access_key", profile.accessKey());
        fields.put("profile_id", profile.profileId());
        fields.put("transaction_uuid", UUID.randomUUID().toString().replace("-", ""));
        fields.put("signed_date_time", SIGNED_DATE_TIME.format(clock.instant().truncatedTo(ChronoUnit.SECONDS)));
        fields.put("locale", values.locale(request.language()));
        fields.put("transaction_type", SALE);
        fields.put("reference_number", request.chargeId().toString());
        fields.put("amount", CybersourceAmounts.format(request.amount(), request.currency()));
        fields.put("currency", request.currency());
        if (!values.receiptUrl().isEmpty()) {
            fields.put("override_custom_receipt_page", values.receiptUrl());
            fields.put("override_custom_cancel_page", values.receiptUrl());
        }
        if (!values.notificationUrl().isEmpty()) {
            fields.put("override_backoffice_post_url", values.notificationUrl());
        }
        // Every field is signed (the guide's advice), signed_field_names included; Motoria sends no card field.
        String names = String.join(",", fields.keySet()) + ",signed_field_names";
        fields.put("signed_field_names", names);
        fields.put("signature", SecureAcceptanceSignature.sign(fields, names, profile.secretKey()));
        return Optional.of(new HostedForm(values.checkoutUrl(), fields));
    }

    @Override
    public GatewayEvent parseWebhook(Map<String, String> headers, byte[] body) {
        SecureAcceptanceResponse response = verified(body);
        CybersourceDecision decision = response.decision()
                .orElseThrow(() -> new InvalidSignatureException("Unknown decision"));
        UUID chargeId = response.chargeId().orElseThrow(() -> new InvalidSignatureException("Unknown reference"));
        String profile = response.profile(settings()).map(CybersourceProfile::logicalId).orElseThrow();
        String currency = response.signed("req_currency").orElse(null);
        if (decision == CybersourceDecision.ACCEPT) {
            String transactionId = response.signed("transaction_id")
                    .filter(value -> value.matches("[A-Za-z0-9]{1,40}"))
                    .orElseThrow(() -> new InvalidSignatureException("Accepted without a transaction id"));
            // auth_amount is what the issuer approved (reason 110 is a partial approval): a different amount than the
            // charge is never accepted as payment and is refunded by ChargeService. It must be signed: the amount
            // requested (req_amount) says nothing about what was approved, so an acceptance without it is refused
            // (the reconciliation by lookup still finds a real sale).
            BigDecimal amount = response.signed("auth_amount").filter(value -> !value.isBlank())
                    .map(CybersourceAmounts::parse)
                    .orElseThrow(() -> new InvalidSignatureException("Accepted without a signed auth_amount"));
            return new GatewayEvent(eventId(transactionId), EventType.PAID, chargeId,
                    profile + ":" + chargeId + ":" + transactionId, amount, currency);
        }
        String attempt = response.signed("transaction_id")
                .or(() -> response.signed("req_transaction_uuid")).orElse("none");
        Log.infov("payment.cybersource.notice charge={0} decision={1} reason={2}", chargeId, decision,
                response.signed("reason_code").orElse("-"));
        return new GatewayEvent("sa:" + decision.name().toLowerCase() + ":" + attempt, decision.eventType(), chargeId,
                null, response.signed("req_amount").map(CybersourceAmounts::parse).orElse(null), currency);
    }

    @Override
    public Optional<BrowserReturn> parseBrowserReturn(Map<String, String> headers, byte[] body) {
        try {
            SecureAcceptanceResponse response = verified(body);
            Optional<UUID> chargeId = response.chargeId();
            Optional<CybersourceDecision> decision = response.decision();
            if (chargeId.isEmpty() || decision.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new BrowserReturn(chargeId.get(), decision.get().outcome()));
        } catch (InvalidSignatureException exception) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<GatewayEvent> lookup(LookupRequest request) {
        Optional<Reference> reference = Reference.parse(request.providerRef());
        if (reference.isEmpty()) {
            return Optional.empty();
        }
        CybersourceProfile profile = settings().byLogicalId(reference.get().profile()).orElse(null);
        if (profile == null) {
            return Optional.empty();
        }
        for (CybersourceRestClient.TransactionSummary summary : rest().searchByCode(profile,
                request.chargeId().toString())) {
            // A sale that was settled (ics_bill) and not voided is a payment, whatever the browser did.
            if (request.chargeId().toString().equals(summary.code()) && summary.succeeded("ics_bill")
                    && !summary.succeeded("ics_void") && summary.id().matches("[A-Za-z0-9]{1,40}")) {
                return Optional.of(new GatewayEvent(eventId(summary.id()), EventType.PAID, request.chargeId(),
                        profile.logicalId() + ":" + request.chargeId() + ":" + summary.id(), summary.amount(),
                        summary.currency().isBlank() ? request.currency() : summary.currency().toUpperCase()));
            }
        }
        return Optional.empty();
    }

    /**
     * Returns money of a paid charge. Each refund of a charge travels with its own client reference code
     * ({@link RefundRequest#key()}: charge id and refund number), so it is safe to repeat and partial refunds do not
     * hide each other:
     * <ol>
     *   <li>it first searches what was already done (a call that timed out may have succeeded): a credit or a void
     *       with the code of THIS refund, or a void of the sale, mean the money is back; an earlier credit of another
     *       refund of the same charge does not. When the search fails nothing is sent (the retry comes later);</li>
     *   <li>a void cancels the whole sale, so it is only tried when the refund is for everything that was paid;</li>
     *   <li>otherwise (or when the sale is already settled and cannot be voided) a follow-on refund for the amount.</li>
     * </ol>
     * Refunds sent before the per-refund code existed carried the charge id as code: for the first refund of a charge
     * a credit with that code still counts as done.
     */
    @Override
    public RefundResult refund(RefundRequest request) {
        Reference reference = Reference.parse(request.providerRef()).orElse(null);
        if (reference == null || reference.transactionId() == null) {
            return new RefundResult(false, "payment transaction unknown");
        }
        CybersourceProfile profile = settings().byLogicalId(reference.profile()).orElse(null);
        if (profile == null) {
            return new RefundResult(false, "profile " + reference.profile() + " not configured");
        }
        String chargeCode = reference.chargeId().toString();
        String refundCode = chargeCode + "-r" + Math.max(1, request.sequence());
        for (CybersourceRestClient.TransactionSummary summary : rest().searchByCode(profile, refundCode)) {
            if (refundCode.equals(summary.code())
                    && (summary.succeeded("ics_credit") || summary.succeeded("ics_void"))) {
                return new RefundResult(true, "already returned");
            }
        }
        for (CybersourceRestClient.TransactionSummary summary : rest().searchByCode(profile, chargeCode)) {
            if (!chargeCode.equals(summary.code())) {
                continue;
            }
            if (summary.succeeded("ics_void")) {
                // The sale itself was cancelled: there is no money left to give back, whatever this refund asked.
                return new RefundResult(true, "already voided");
            }
            if (request.first() && summary.succeeded("ics_credit")) {
                return new RefundResult(true, "already returned");
            }
        }
        if (request.whole()) {
            CybersourceRestClient.Result voided = rest().voidPayment(profile, reference.transactionId(), refundCode);
            if (voided.created() && "VOIDED".equalsIgnoreCase(voided.field("status"))) {
                return new RefundResult(true, "voided");
            }
        }
        CybersourceRestClient.Result refunded = rest().refundPayment(profile, reference.transactionId(), refundCode,
                request.amount(), request.currency());
        String status = refunded.field("status");
        if (refunded.created() && ("PENDING".equalsIgnoreCase(status) || "TRANSMITTED".equalsIgnoreCase(status))) {
            return new RefundResult(true, "refund " + status.toLowerCase());
        }
        return new RefundResult(false, "refund HTTP " + refunded.status() + " " + status);
    }

    private SecureAcceptanceResponse verified(byte[] body) {
        SecureAcceptanceResponse response;
        try {
            response = SecureAcceptanceResponse.parse(body);
        } catch (IllegalArgumentException exception) {
            throw new InvalidSignatureException("Unreadable response");
        }
        if (!response.verify(settings())) {
            throw new InvalidSignatureException("Signature does not verify");
        }
        return response;
    }

    /** Same id for the notification and the reconciliation of one payment: it is applied once. */
    static String eventId(String transactionId) {
        return "txn:" + transactionId;
    }

    /** {@code <profile>:<charge id>[:<transaction id>]}. */
    record Reference(String profile, UUID chargeId, String transactionId) {

        static Optional<Reference> parse(String value) {
            if (value == null) {
                return Optional.empty();
            }
            String[] parts = value.split(":");
            if (parts.length < 2 || parts.length > 3) {
                return Optional.empty();
            }
            try {
                return Optional.of(new Reference(parts[0], UUID.fromString(parts[1]),
                        parts.length == 3 ? parts[2] : null));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        }
    }
}
