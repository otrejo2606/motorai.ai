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

    /**
     * Monthly settlement of what a partner owes Motoria (add-estudio-crediticio D13, {@code settlement.ready}): one
     * line per request with its MOT code. OmniaBrain invoices it and reports the collection.
     */
    void reportSettlement(SettlementReport settlement);

    /** A claim case opened in Motoria: OmniaBrain opens its ticket (design D6). */
    void openTicket(ClaimTicketData ticket);

    /** A claim case changed in Motoria. */
    void updateTicket(ClaimTicketData ticket);

    /**
     * An online insurance quote for Broker Nexus, OmniaBrain's broker (add-respaldo-aliados D14): the answer comes back
     * by webhook as {@code insurance.quote.ready}. Sent only with the client's consent.
     */
    void requestInsuranceQuote(InsuranceQuoteRequest quote);

    /** The client chose an option of an online quote: the broker (GSI) formalizes it. */
    void reportInsuranceQuoteChosen(InsuranceQuoteChoice choice);

    /**
     * Minimum data to quote (Costa Rica). TODO(Broker Nexus): field names provisional until its documentation arrives.
     *
     * @param coverages CIVIL_LIABILITY, OWN_DAMAGE, THEFT, ROADSIDE
     */
    record InsuranceQuoteRequest(UUID quoteId, String quoteCode, String broker, String plate, String brand,
                                 String model, int year, String vehicleType, String vehicleUse,
                                 BigDecimal insuredValue, String currency, String holderName, String holderIdType,
                                 String holderIdNumber, java.time.LocalDate holderBirthDate, String province,
                                 String phone, String email, java.util.List<String> coverages, String deductible,
                                 String consentVersion, Instant consentedAt, Instant requestedAt) {
    }

    /** The option the client chose; {@code requestCode} is the MOT-XXXXX request the broker formalizes. */
    record InsuranceQuoteChoice(UUID quoteId, String quoteCode, String externalReference, String adapter,
                                String broker, String insurer, String externalOptionId, BigDecimal annualPremium,
                                BigDecimal monthlyPremium, String currency, String requestCode, Instant chosenAt) {
    }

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

    /**
     * @param settlementId the idempotency key
     * @param product      FINANCING
     */
    record SettlementReport(UUID settlementId, String product, UUID partnerId, String partnerName, String period,
                            String currency, BigDecimal totalAmount, java.util.List<SettlementLine> lines,
                            Instant generatedAt) {
    }

    /** @param mode PER_REQUEST or PER_DISBURSEMENT; @param kind REQUEST_FEE, DISBURSEMENT_FEE or LEASING_FEE */
    record SettlementLine(String code, UUID requestId, Instant accruedAt, String mode, String kind, BigDecimal baseUsd,
                          BigDecimal advanceDeducted, BigDecimal amount) {
    }

    /** Minimum data of a case (design D8): no report, no photos. */
    record ClaimTicketData(UUID claimId, String code, String contractNumber, String component, String status,
                           boolean preexisting) {
    }
}
