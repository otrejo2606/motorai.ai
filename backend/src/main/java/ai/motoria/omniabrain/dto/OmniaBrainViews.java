package ai.motoria.omniabrain.dto;

import ai.motoria.common.port.AgencyPlanPort;
import ai.motoria.omniabrain.domain.AgencyContract;
import ai.motoria.omniabrain.domain.IntegrationAlert;
import ai.motoria.omniabrain.domain.IntegrationLogEntry;
import ai.motoria.omniabrain.domain.OutboundEvent;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Backoffice views of the OmniaBrain integration. */
public final class OmniaBrainViews {

    private OmniaBrainViews() {
    }

    /**
     * @param webhookPath where OmniaBrain must send its webhooks
     * @param signingConfigured outbound and inbound keys configured (values are never shown)
     */
    public record Status(boolean enabled, String adapter, boolean simulator, boolean paymentsThroughOmniaBrain,
                         boolean signingConfigured, String webhookPath, Map<String, Long> outbox, long openAlerts) {
    }

    public record Outbound(UUID id, String eventType, int version, String idempotencyKey, String reference,
                           String status, String adapter, int attempts, Instant nextAttemptAt, String lastError,
                           String externalRef, Instant occurredAt, Instant sentAt, Instant confirmedAt,
                           String payload) {

        public static Outbound of(OutboundEvent event) {
            return new Outbound(event.getId(), event.getEventType(), event.getSchemaVersion(),
                    event.getIdempotencyKey(), event.getReference(), event.getStatus().name(), event.getAdapter(),
                    event.getAttempts(), event.getNextAttemptAt(), event.getLastError(), event.getExternalRef(),
                    event.getOccurredAt(), event.getSentAt(), event.getConfirmedAt(), event.getPayloadJson());
        }
    }

    public record LogEntry(UUID id, Instant at, String direction, String eventType, String eventId, String reference,
                           String outcome, String detail, String actor) {

        public static LogEntry of(IntegrationLogEntry entry) {
            return new LogEntry(entry.getId(), entry.getAt(), entry.getDirection().name(), entry.getEventType(),
                    entry.getEventId(), entry.getReference(), entry.getOutcome(), entry.getDetail(), entry.getActor());
        }
    }

    public record Alert(UUID id, String kind, UUID outboxId, String eventType, String reference, String detail,
                        Instant createdAt, Instant resolvedAt, String resolvedBy) {

        public static Alert of(IntegrationAlert alert) {
            return new Alert(alert.getId(), alert.getKind().name(), alert.getOutboxId(), alert.getEventType(),
                    alert.getReference(), alert.getDetail(), alert.getCreatedAt(), alert.getResolvedAt(),
                    alert.getResolvedBy());
        }
    }

    /**
     * @param planMonthlyPrice price per month of the configured plan (add-plan-maestro-comercial D5); null for a plan
     *                         that is not configured (quoted agreement) or without plan
     */
    public record Contract(UUID dealerId, String contractRef, String status, String plan, Integer maxListings,
                           Instant periodEnd, String source, Instant updatedAt, BigDecimal planMonthlyPrice,
                           String planCurrency) {

        public static Contract of(AgencyContract contract) {
            return of(contract, null);
        }

        public static Contract of(AgencyContract contract, AgencyPlanPort.Plan plan) {
            return new Contract(contract.getDealerId(), contract.getContractRef(), contract.getStatus().name(),
                    contract.getPlan(), contract.getMaxListings(), contract.getPeriodEnd(), contract.getSource().name(),
                    contract.getUpdatedAt(), plan == null ? null : plan.monthlyPrice(),
                    plan == null ? null : plan.currency());
        }
    }

    /** Result of a simulated webhook: what the real endpoint would have answered. */
    public record Simulation(String status, String outcome) {
    }
}
