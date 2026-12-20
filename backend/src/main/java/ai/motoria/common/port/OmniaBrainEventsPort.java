package ai.motoria.common.port;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Administrative events that Motoria reports to OmniaBrain (add-integracion-omniabrain, design D4 to D6), implemented by
 * the omniabrain module. Each call writes one event in the integration outbox inside the caller's transaction, keyed by
 * an idempotency key, so a retried change never reports the same fact twice. With {@code motoria.omniabrain.enabled=false}
 * every call does nothing.
 */
public interface OmniaBrainEventsPort {

    boolean enabled();

    /** A billable use under an agency contract (design D4): featured placements, verifications billed apart. */
    void reportUsage(UsageReport usage);

    /** An event attributable to a partner request inside its window (design D5). */
    void reportAttribution(AttributionReport attribution);

    /** A claim case opened in Motoria: OmniaBrain opens its ticket (design D6). */
    void openTicket(ClaimTicketData ticket);

    /** A claim case changed in Motoria. */
    void updateTicket(ClaimTicketData ticket);

    /**
     * @param kind           FEATURED, VERIFICATION_ORDER, ...
     * @param customerId     Motoria user (agency) that uses the service
     * @param reference      id of the service in Motoria
     * @param prepaidChargeId one-off charge that already paid it, if any (OmniaBrain must not bill it again)
     */
    record UsageReport(String kind, UUID customerId, String reference, int quantity, BigDecimal amount, String currency,
                       UUID prepaidChargeId, Instant occurredAt) {
    }

    /**
     * @param eventId Motoria's attribution event id; the idempotency key
     * @param kind    CONTACT, CLOSING, CANCELLATION, RENEWAL
     */
    record AttributionReport(UUID eventId, UUID requestId, UUID partnerId, UUID agreementId, String kind,
                             BigDecimal baseAmount, BigDecimal expectedAmount, String currency, boolean attributable,
                             String period, Instant occurredAt) {
    }

    /** Minimum data of a case (design D8): no report, no photos. */
    record ClaimTicketData(UUID claimId, String code, String contractNumber, String component, String status,
                           boolean preexisting) {
    }
}
