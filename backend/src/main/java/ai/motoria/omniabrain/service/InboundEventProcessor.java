package ai.motoria.omniabrain.service;

import ai.motoria.common.port.ExternalChargeConfirmationPort;
import ai.motoria.common.port.ExternalClaimDeskPort;
import ai.motoria.omniabrain.domain.AgencyContract;
import ai.motoria.omniabrain.domain.AgencyContractStatus;
import ai.motoria.omniabrain.domain.ContractSource;
import ai.motoria.omniabrain.domain.InboundReceipt;
import ai.motoria.omniabrain.domain.LogDirection;
import ai.motoria.omniabrain.domain.OutboundEvent;
import ai.motoria.omniabrain.integration.OmniaBrainEventTypes;
import ai.motoria.omniabrain.repository.InboundReceiptRepository;
import ai.motoria.omniabrain.repository.IntegrationAlertRepository;
import ai.motoria.omniabrain.repository.OutboundEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Applies one verified inbound event, once (design D7). The receipt, the change and its log entry commit together; an
 * invalid transition throws and rolls everything back (the caller logs the rejection in its own transaction).
 */
@ApplicationScoped
public class InboundEventProcessor {

    public static final String PROCESSED = "PROCESSED";
    public static final String DUPLICATE = "DUPLICATE";

    @Inject
    InboundReceiptRepository receipts;

    @Inject
    OutboundEventRepository outbound;

    @Inject
    IntegrationAlertRepository alerts;

    @Inject
    ExternalChargeConfirmationPort charges;

    @Inject
    ExternalClaimDeskPort claimDesk;

    @Inject
    ContractService contracts;

    @Inject
    IntegrationLog log;

    /** @param source who emitted it: OMNIABRAIN for real webhooks, SIMULATOR for the demo */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public String process(InboundEnvelope envelope, ContractSource source) {
        if (receipts.exists(envelope.eventId())) {
            log.record(LogDirection.INBOUND, envelope.type(), envelope.eventId(), null, DUPLICATE, null);
            return DUPLICATE;
        }
        String reference;
        String outcome;
        switch (envelope.type()) {
            case OmniaBrainEventTypes.CHARGE_PAID, OmniaBrainEventTypes.CHARGE_FAILED,
                    OmniaBrainEventTypes.CHARGE_REFUNDED -> {
                reference = envelope.requiredUuid("chargeId").toString();
                outcome = charge(envelope);
            }
            case OmniaBrainEventTypes.CONTRACT_STATUS_CHANGED -> {
                reference = envelope.requiredText("contractRef");
                outcome = contract(envelope, source);
            }
            case OmniaBrainEventTypes.TICKET_STATUS_CHANGED -> {
                reference = envelope.requiredText("caseReference");
                String status = envelope.requiredText("status").toUpperCase(Locale.ROOT);
                claimDesk.applyTicketStatus(reference, status, new ExternalClaimDeskPort.TicketDecision(
                        envelope.text("note"), envelope.text("clause"), envelope.decimal("authorizedAmount"),
                        envelope.decimal("deductible"), envelope.text("workshop"),
                        envelope.text("preexistingAuthorization")));
                outcome = status;
            }
            case OmniaBrainEventTypes.RECONCILIATION_CONFIRMED -> {
                UUID reconciliationId = envelope.uuid("reconciliationId");
                if (reconciliationId != null) {
                    claimDesk.reconciliationConfirmed(reconciliationId, envelope.text("note"));
                }
                int confirmed = confirmOutbound(envelope);
                reference = reconciliationId == null ? null : reconciliationId.toString();
                outcome = "CONFIRMED:" + confirmed;
            }
            case OmniaBrainEventTypes.EVENT_CONFIRMED -> {
                int confirmed = confirmOutbound(envelope);
                reference = null;
                outcome = "CONFIRMED:" + confirmed;
            }
            default -> throw new IllegalArgumentException("Unknown event type " + envelope.type());
        }
        receipts.persist(InboundReceipt.of(envelope.eventId(), envelope.type(), PROCESSED, Instant.now()));
        log.record(LogDirection.INBOUND, envelope.type(), envelope.eventId(), reference, PROCESSED, outcome);
        return PROCESSED;
    }

    private String charge(InboundEnvelope envelope) {
        ExternalChargeConfirmationPort.Kind kind = switch (envelope.type()) {
            case OmniaBrainEventTypes.CHARGE_PAID -> ExternalChargeConfirmationPort.Kind.PAID;
            case OmniaBrainEventTypes.CHARGE_FAILED -> ExternalChargeConfirmationPort.Kind.FAILED;
            default -> ExternalChargeConfirmationPort.Kind.REFUNDED;
        };
        java.math.BigDecimal amount = envelope.decimal("amount");
        String currency = envelope.text("currency");
        if (kind == ExternalChargeConfirmationPort.Kind.PAID && (amount == null || currency == null)) {
            // The service starts only when the reported amount and currency match the charge exactly.
            throw new IllegalArgumentException("A paid event needs amount and currency");
        }
        String documentKey = kind == ExternalChargeConfirmationPort.Kind.REFUNDED ? envelope.text("creditNoteKey")
                : envelope.text("invoiceKey");
        String documentUrl = kind == ExternalChargeConfirmationPort.Kind.REFUNDED ? envelope.text("creditNoteUrl")
                : envelope.text("invoiceUrl");
        if (documentUrl != null && !documentUrl.startsWith("https://") && !documentUrl.startsWith("http://localhost")) {
            throw new IllegalArgumentException("Document links must be https");
        }
        return charges.apply(new ExternalChargeConfirmationPort.ChargeEvent(envelope.eventId(), kind,
                envelope.requiredUuid("chargeId"), envelope.text("externalChargeId"), amount, currency, documentKey,
                documentUrl));
    }

    private String contract(InboundEnvelope envelope, ContractSource source) {
        UUID dealerId = envelope.requiredUuid("customerReference");
        AgencyContractStatus status;
        try {
            status = AgencyContractStatus.valueOf(envelope.requiredText("status").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Invalid contract status");
        }
        JsonNode limits = envelope.data().path("limits");
        Integer maxListings = limits.isObject() ? envelope.integer(limits, "maxListings") : null;
        AgencyContract.Change change = new AgencyContract.Change(envelope.requiredText("contractRef"), status,
                envelope.text("plan"), maxListings, limits.isObject() ? limits.toString() : null,
                envelope.instantField("periodEnd"),
                envelope.occurredAt() == null ? Instant.now() : envelope.occurredAt(), source);
        boolean applied = contracts.apply(dealerId, change, LogDirection.INBOUND, envelope.eventId());
        return applied ? status.name() : "OUT_OF_ORDER";
    }

    private int confirmOutbound(InboundEnvelope envelope) {
        List<UUID> ids = new ArrayList<>();
        for (String value : envelope.strings("eventIds")) {
            try {
                ids.add(UUID.fromString(value));
            } catch (IllegalArgumentException exception) {
                throw new IllegalArgumentException("Invalid event id " + value);
            }
        }
        List<String> keys = envelope.strings("idempotencyKeys");
        Instant now = Instant.now();
        int confirmed = 0;
        for (OutboundEvent event : outbound.byKeysOrIds(keys, ids)) {
            if (event.confirm(now)) {
                confirmed++;
                alerts.openFor(event.getId()).forEach(alert -> alert.resolve("omniabrain", now));
            }
        }
        return confirmed;
    }
}
