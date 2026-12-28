package ai.motoria.omniabrain.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ExternalChargePort;
import ai.motoria.common.port.OmniaBrainEventsPort;
import ai.motoria.common.port.UserContactPort;
import ai.motoria.common.port.UserContactSnapshot;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.integration.OmniaBrainPort;
import ai.motoria.omniabrain.integration.OmniaBrainTransport;
import ai.motoria.omniabrain.integration.SimulatorOmniaBrainTransport;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Implementation of {@link OmniaBrainPort} and of the shared ports other modules use (design D3 to D7). Events go to the
 * outbox in the caller's transaction; charges and refunds call the adapter at once. With the integration disabled the
 * event methods do nothing, so the rest of Motoria behaves exactly as before.
 */
@ApplicationScoped
public class OmniaBrainService implements OmniaBrainPort, OmniaBrainEventsPort, ExternalChargePort {

    static final String ERROR_UNAVAILABLE = "OMNIABRAIN_UNAVAILABLE";

    @Inject
    OmniaBrainSettings settings;

    @Inject
    OmniaBrainTransports transports;

    @Inject
    OutboxWriter outbox;

    @Inject
    IntegrationLog log;

    @Inject
    UserContactPort contacts;

    @Inject
    ChargePort chargePort;

    @Inject
    OmniaBrainSimulator simulator;

    @Override
    public boolean enabled() {
        return settings.enabled();
    }

    @Override
    public boolean simulated() {
        return settings.simulator();
    }

    // ---------- outbox events ----------

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void upsertCustomer(Customer customer) {
        if (!enabled()) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reference", customer.userId().toString());
        data.put("name", customer.name());
        data.put("email", customer.email());
        data.put("fiscalId", customer.fiscalId());
        String fingerprint = fingerprint(customer.name(), customer.email(), customer.fiscalId());
        outbox.enqueue(OmniaBrainEventTypes.CUSTOMER_UPSERTED, "customer:" + customer.userId() + ":" + fingerprint,
                customer.userId().toString(), data);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reportUsage(UsageReport usage) {
        reportUsageEvent(usage);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reportUsageEvent(UsageReport usage) {
        if (!enabled()) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("kind", usage.kind());
        data.put("customerReference", usage.customerId().toString());
        data.put("reference", usage.reference());
        data.put("quantity", usage.quantity());
        data.put("amount", usage.amount() == null ? null : usage.amount().toPlainString());
        data.put("currency", usage.currency());
        data.put("prepaidChargeReference", usage.prepaidChargeId() == null ? null : usage.prepaidChargeId().toString());
        data.put("occurredAt", usage.occurredAt().toString());
        outbox.enqueue(OmniaBrainEventTypes.USAGE_REPORTED, "usage:" + usage.kind() + ":" + usage.reference(),
                usage.reference(), data);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reportAttribution(AttributionReport attribution) {
        reportAttributionEvent(attribution);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reportAttributionEvent(AttributionReport attribution) {
        if (!enabled()) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("attributionEventId", attribution.eventId().toString());
        data.put("requestReference", attribution.requestId().toString());
        data.put("partnerReference", attribution.partnerId() == null ? null : attribution.partnerId().toString());
        data.put("agreementReference", attribution.agreementId() == null ? null : attribution.agreementId().toString());
        data.put("kind", attribution.kind());
        data.put("baseAmount", attribution.baseAmount() == null ? null : attribution.baseAmount().toPlainString());
        data.put("expectedAmount", attribution.expectedAmount() == null ? null
                : attribution.expectedAmount().toPlainString());
        data.put("currency", attribution.currency());
        data.put("attributable", attribution.attributable());
        data.put("period", attribution.period());
        data.put("occurredAt", attribution.occurredAt().toString());
        outbox.enqueue(OmniaBrainEventTypes.ATTRIBUTION_REPORTED, "attribution:" + attribution.eventId(),
                attribution.requestId().toString(), data);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reportSettlement(SettlementReport settlement) {
        if (!enabled()) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("settlementReference", settlement.settlementId().toString());
        data.put("product", settlement.product());
        data.put("partnerReference", settlement.partnerId() == null ? null : settlement.partnerId().toString());
        data.put("partnerName", settlement.partnerName());
        data.put("period", settlement.period());
        data.put("currency", settlement.currency());
        data.put("totalAmount", settlement.totalAmount().toPlainString());
        data.put("lines", settlement.lines().stream().map(line -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", line.code());
            row.put("requestReference", line.requestId().toString());
            row.put("accruedAt", line.accruedAt().toString());
            row.put("mode", line.mode());
            row.put("kind", line.kind());
            row.put("baseUsd", line.baseUsd() == null ? null : line.baseUsd().toPlainString());
            row.put("advanceDeducted", line.advanceDeducted() == null ? null : line.advanceDeducted().toPlainString());
            row.put("amount", line.amount().toPlainString());
            return row;
        }).toList());
        data.put("generatedAt", settlement.generatedAt().toString());
        outbox.enqueue(OmniaBrainEventTypes.SETTLEMENT_READY, "settlement:" + settlement.settlementId(),
                settlement.settlementId().toString(), data);
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void openTicket(ClaimTicketData ticket) {
        if (!enabled()) {
            return;
        }
        outbox.enqueue(OmniaBrainEventTypes.TICKET_OPENED, "ticket:" + ticket.claimId() + ":opened", ticket.code(),
                ticketData(ticket));
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void updateTicket(ClaimTicketData ticket) {
        if (!enabled()) {
            return;
        }
        outbox.enqueue(OmniaBrainEventTypes.TICKET_UPDATED, "ticket:" + ticket.claimId() + ":" + ticket.status()
                + ":" + UUID.randomUUID(), ticket.code(), ticketData(ticket));
    }

    /**
     * {@code insurance.quote.requested} (add-respaldo-aliados D14): the data the client authorized, for Broker Nexus.
     * TODO(Broker Nexus): field names and the path of the http adapter are provisional until its documentation arrives.
     */
    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void requestInsuranceQuote(InsuranceQuoteRequest quote) {
        if (!enabled()) {
            return;
        }
        Map<String, Object> vehicle = new LinkedHashMap<>();
        vehicle.put("plate", quote.plate());
        vehicle.put("brand", quote.brand());
        vehicle.put("model", quote.model());
        vehicle.put("year", quote.year());
        vehicle.put("type", quote.vehicleType());
        vehicle.put("use", quote.vehicleUse());
        vehicle.put("insuredValue", quote.insuredValue().toPlainString());
        vehicle.put("currency", quote.currency());
        Map<String, Object> holder = new LinkedHashMap<>();
        holder.put("name", quote.holderName());
        holder.put("idType", quote.holderIdType());
        holder.put("idNumber", quote.holderIdNumber());
        holder.put("birthDate", quote.holderBirthDate() == null ? null : quote.holderBirthDate().toString());
        holder.put("province", quote.province());
        holder.put("phone", quote.phone());
        holder.put("email", quote.email());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("quoteReference", quote.quoteCode());
        data.put("quoteId", quote.quoteId().toString());
        data.put("broker", quote.broker());
        data.put("vehicle", vehicle);
        data.put("holder", holder);
        data.put("coverages", quote.coverages());
        data.put("deductiblePreference", quote.deductible());
        data.put("consentVersion", quote.consentVersion());
        data.put("consentedAt", quote.consentedAt().toString());
        data.put("requestedAt", quote.requestedAt().toString());
        outbox.enqueue(OmniaBrainEventTypes.INSURANCE_QUOTE_REQUESTED, "insurance-quote:" + quote.quoteId()
                + ":requested", quote.quoteCode(), data);
    }

    /** {@code insurance.quote.chosen}: the option the client chose, for the broker (GSI) to formalize. */
    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public void reportInsuranceQuoteChosen(InsuranceQuoteChoice choice) {
        if (!enabled()) {
            return;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("quoteReference", choice.quoteCode());
        data.put("quoteId", choice.quoteId().toString());
        data.put("externalReference", choice.externalReference());
        data.put("adapter", choice.adapter());
        data.put("broker", choice.broker());
        data.put("insurer", choice.insurer());
        data.put("externalOptionId", choice.externalOptionId());
        data.put("annualPremium", choice.annualPremium().toPlainString());
        data.put("monthlyPremium", choice.monthlyPremium().toPlainString());
        data.put("currency", choice.currency());
        data.put("requestReference", choice.requestCode());
        data.put("chosenAt", choice.chosenAt().toString());
        outbox.enqueue(OmniaBrainEventTypes.INSURANCE_QUOTE_CHOSEN, "insurance-quote:" + choice.quoteId() + ":chosen",
                choice.quoteCode(), data);
    }

    private static Map<String, Object> ticketData(ClaimTicketData ticket) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseReference", ticket.code());
        data.put("caseId", ticket.claimId().toString());
        data.put("contractNumber", ticket.contractNumber());
        data.put("component", ticket.component());
        data.put("status", ticket.status());
        data.put("preexisting", ticket.preexisting());
        return data;
    }

    // ---------- charges (synchronous) ----------

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public ChargeLink requestCharge(ChargeOrder order) {
        if (!enabled()) {
            throw new BusinessRuleException(ERROR_UNAVAILABLE, "The OmniaBrain integration is disabled");
        }
        OmniaBrainTransport transport = transports.active();
        UserContactSnapshot contact = order.payerId() == null ? null : contacts.findContact(order.payerId()).orElse(null);
        Customer customer = new Customer(order.payerId(), contact == null ? null : contact.fullName(),
                contact == null ? null : contact.email(), null);
        ChargeLink link;
        try {
            link = transport.requestCharge(order, customer);
        } catch (RuntimeException exception) {
            log.recordSeparately(LogDirection.OUTBOUND, OmniaBrainEventTypes.CHARGE_REQUESTED, null,
                    order.chargeId().toString(), "FAILED", exception.getClass().getSimpleName());
            throw new DependencyUnavailableException(ERROR_UNAVAILABLE, "OmniaBrain is not available", exception);
        }
        if (transport.manual()) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reference", order.chargeId().toString());
            data.put("service", order.purpose() == null ? null : order.purpose().name());
            data.put("amount", order.amount().toPlainString());
            data.put("currency", order.currency());
            data.put("description", order.description());
            data.put("customerReference", Objects.toString(order.payerId(), null));
            data.put("customerName", customer.name());
            data.put("customerEmail", customer.email());
            outbox.enqueue(OmniaBrainEventTypes.CHARGE_REQUESTED, "charge:" + order.chargeId(),
                    order.chargeId().toString(), data);
        } else {
            log.record(LogDirection.OUTBOUND, OmniaBrainEventTypes.CHARGE_REQUESTED, null, order.chargeId().toString(),
                    "ACCEPTED", "external=" + link.externalChargeId());
        }
        return link;
    }

    @Override
    @Transactional(Transactional.TxType.MANDATORY)
    public boolean refundCharge(RefundOrder order) {
        if (!enabled()) {
            return false;
        }
        OmniaBrainTransport transport = transports.active();
        if (transport.manual()) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reference", order.chargeId().toString());
            data.put("externalChargeId", order.externalChargeId());
            data.put("amount", order.amount().toPlainString());
            data.put("currency", order.currency());
            outbox.enqueue(OmniaBrainEventTypes.CHARGE_REFUND_REQUESTED, "refund:" + order.chargeId(),
                    order.chargeId().toString(), data);
            return false;
        }
        boolean accepted;
        try {
            accepted = transport.refund(order);
        } catch (RuntimeException exception) {
            Log.warnv("omniabrain.refund.error charge={0} error={1}", order.chargeId(),
                    exception.getClass().getSimpleName());
            accepted = false;
        }
        log.record(LogDirection.OUTBOUND, OmniaBrainEventTypes.CHARGE_REFUND_REQUESTED, null,
                order.chargeId().toString(), accepted ? "ACCEPTED" : "PENDING", null);
        return accepted;
    }

    @Override
    public void simulatePayment(UUID chargeId, boolean succeed) {
        if (!simulated()) {
            throw new IllegalStateException("Only the OmniaBrain simulator can simulate a payment");
        }
        ChargeSnapshot charge = chargePort.find(chargeId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown charge"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("chargeId", charge.id().toString());
        data.put("externalChargeId", "SIM-CH-" + charge.id());
        data.put("amount", charge.amount().toPlainString());
        data.put("currency", charge.currency());
        if (succeed) {
            data.put("invoiceKey", SimulatorOmniaBrainTransport.demoKey("FE"));
            data.put("invoiceUrl", settings.portalUrl("/payments/" + charge.id() + "#comprobante-demo"));
        }
        simulator.emit(succeed ? OmniaBrainEventTypes.CHARGE_PAID : OmniaBrainEventTypes.CHARGE_FAILED, data);
    }

    static String fingerprint(String... values) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : values) {
                digest.update(Objects.toString(value, "").getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest()).substring(0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
