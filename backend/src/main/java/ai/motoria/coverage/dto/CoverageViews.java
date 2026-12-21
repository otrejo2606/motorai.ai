package ai.motoria.coverage.dto;

import ai.motoria.coverage.domain.AttributionKind;
import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.ContractStatus;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.IncludedWarrantyStatus;
import ai.motoria.coverage.domain.LineStatus;
import ai.motoria.coverage.domain.OfferStatus;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.domain.ReconciliationStatus;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.RequestSource;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.RuleMode;
import ai.motoria.coverage.domain.RvScope;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Views of add-respaldo-aliados. */
public final class CoverageViews {

    private CoverageViews() {
    }

    /**
     * Public settings for the portal: partners signed or in negotiation, the optional warranty (D12), the insurance
     * broker (D13, now the fallback contact), the online insurance quote (D14) and the included warranty offer (D11, replaced: {@code available} is false by default).
     */
    public record PublicSettings(boolean partnersLive, String consentVersion, IncludedOffer includedWarranty,
                                 WarrantyCatalog warranty, InsuranceBroker insuranceBroker,
                                 InsuranceQuoteViews.QuoteSettings insuranceQuote) {
    }

    /** A plan of the optional warranty with its starting price; {@code available} false means reserved. */
    public record WarrantyPlan(int months, BigDecimal startingPrice, boolean available) {
    }

    /**
     * What the buyer sees before asking for the optional warranty (D12): components (engine and transmission first),
     * exclusions, deductible, cap, waiting period, workshops and target times. A null deductible, cap or workshops
     * means «por confirmar con el aliado». {@code partnerConfirmed} is true only with a provider agreement in force.
     */
    public record WarrantyCatalog(String currency, List<WarrantyPlan> plans, List<ClaimComponent> components,
                                  List<String> exclusions, BigDecimal deductible, BigDecimal maxClaimAmount,
                                  int waitingDays, int waitingKm, String workshops, long reviewHours,
                                  long diagnosisHours, long decisionHours, String termsVersion,
                                  boolean partnerConfirmed) {
    }

    /** Who advises on insurance (D13): the broker and its license; the insurer is the one the broker proposes. */
    public record InsuranceBroker(boolean available, String name, String license) {
    }

    public record IncludedOffer(boolean available, BigDecimal surcharge, BigDecimal totalReference, String currency,
                                int planMonths, List<ClaimComponent> components, int waitingDays, int waitingKm,
                                String termsVersion) {
    }

    /** A partner the buyer can choose; the consent text names it. */
    public record PartnerOption(UUID id, String name, PartnerType type, boolean demo, boolean hasAgreement,
                                String license) {
    }

    /** Where the buyer continues with the partner in the pilot (WhatsApp or portal, with the code). */
    public record Handoff(String mode, String whatsappUrl, String portalUrl, String message) {
    }

    public record Vehicle(String plate, String vinPartial, String brand, String model, Integer year, Integer mileage,
                          Instant capturedAt, String label) {
    }

    public record OfferView(UUID id, String label, String coverages, Integer planMonths, BigDecimal price,
                            BigDecimal deductible, String currency, Instant validUntil, String documentUrl,
                            String terms, OfferStatus status) {
    }

    public record TimelineEntry(String kind, String fromStatus, String toStatus, String note, String recipient,
                                Instant at) {
    }

    /**
     * @param covered true only with an issued policy, an active warranty or a disbursed loan (never for a quote)
     */
    public record RequestView(UUID id, String code, CoverageProduct product, RequestStatus status, boolean covered,
                              String partnerName, UUID partnerId, PartnerType partnerType, String partnerLicense,
                              Vehicle vehicle, UUID listingId,
                              UUID verificationOrderId, UUID creditApplicationId, RequestSource source,
                              String statusNote, boolean awaitingPartnerDecision, Instant createdAt,
                              Instant attributionUntil, BigDecimal closingAmount, String closingCurrency,
                              List<OfferView> offers, UUID contractId, Handoff handoff, List<TimelineEntry> timeline,
                              RequestOrigin origin, Integer requestedPlanMonths, BigDecimal requestedPrice,
                              String requestedCurrency, RvScope rvScope) {
    }

    /** The answer to «Solicitar contacto de …» (D13): the request with its MOT code and who advises. */
    public record BrokerContactView(RequestView request, String brokerName, String brokerLicense) {
    }

    public record ContractView(UUID id, CoverageProduct product, String number, String partnerName, Instant startsAt,
                               Instant endsAt, String claimsChannel, Integer planMonths, List<ClaimComponent> components,
                               BigDecimal premium, BigDecimal maxClaimAmount, String currency, int waitingDays,
                               int waitingKm, ContractStatus status, boolean active, boolean included,
                               boolean upgradeOffered, String vehicleLabel, UUID listingId, String requestCode,
                               String documentUrl, boolean datesVerified) {
    }

    public record ClaimView(UUID id, String code, UUID contractId, String contractNumber, ClaimComponent component,
                            String description, int mileage, ClaimStatus status, boolean preexisting,
                            List<String> coverageWarnings, String decisionNote, String decisionClause,
                            BigDecimal authorizedAmount, BigDecimal deductible, String workshop,
                            boolean reviewAvailable, Instant reviewRequestedAt, Instant statusSince,
                            Instant statusDueAt, boolean delayed, Instant createdAt, Instant closedAt,
                            List<TimelineEntry> timeline) {
    }

    /** «Mis respaldos». */
    public record MyCoverage(List<RequestView> requests, List<ContractView> contracts, List<ClaimView> claims) {
    }

    // ---------- Backoffice ----------

    public record PartnerView(UUID id, String name, PartnerType type, String contactEmail, String whatsapp,
                              String portalUrl, String claimsChannel, UUID bankId, boolean demo, boolean active,
                              Instant updatedAt, String license) {
    }

    public record RuleView(UUID id, RuleEvent event, RuleMode mode, BigDecimal amount, BigDecimal percent,
                           BigDecimal minAmount, BigDecimal maxAmount, boolean deductAdvance) {
    }

    public record AgreementView(UUID id, UUID partnerId, String partnerName, CoverageProduct product, String reference,
                                Instant signedAt, LocalDate validFrom, LocalDate validUntil, int attributionDays,
                                Instant complianceApprovedAt, String currency, String notes, boolean active,
                                boolean inForce, boolean payable, List<RuleView> rules) {
    }

    public record BuyerContact(String name, String phone, String email) {
    }

    public record AttributionLine(UUID id, UUID requestId, String requestCode, CoverageProduct product,
                                  AttributionKind kind, RuleEvent ruleEvent, BigDecimal baseAmount, String currency,
                                  BigDecimal expectedAmount, boolean attributable, String reason, String period,
                                  Instant occurredAt, LineStatus lineStatus, String lineNote) {
    }

    public record BackofficeRequest(RequestView request, BuyerContact buyer, String consentVersion,
                                    Instant consentedAt, RuleEvent contactType, String recordedFailures,
                                    String partnerDecisionNote, boolean priorCustomer, UUID agreementId,
                                    List<RequestStatus> nextStatuses, List<AttributionLine> attribution) {
    }

    public record BackofficeClaim(ClaimView claim, UUID buyerId, BuyerContact buyer, String preexistingNote,
                                  List<UUID> photoIds, String vehicleLabel, Instant escalatedAt,
                                  List<ClaimStatus> nextStatuses) {
    }

    public record ReconciliationView(UUID id, UUID partnerId, String partnerName, String period,
                                     ReconciliationStatus status, BigDecimal expectedTotal, BigDecimal confirmedTotal,
                                     String currency, int acceptedRequests, int closings, int cancellations,
                                     int notAttributable, String note, Instant generatedAt,
                                     List<AttributionLine> lines) {
    }

    /**
     * Backoffice tray counts (D13): requests by status, and for insurance the funnel measured separately — requests,
     * quotes, policies in force and renewals. Motoria records no insurance income by default.
     */
    public record RequestCounts(CoverageProduct product, java.util.Map<RequestStatus, Long> byStatus,
                                InsuranceFunnel insurance) {
    }

    public record InsuranceFunnel(long requests, long quotes, long policies, long renewals,
                                  boolean remunerationEnabled) {
    }

    // ---------- Included warranty ----------

    /**
     * The warranty seal of a listing: only for a warranty really in force (contract with number, start and claims
     * channel, within its dates). The «Se vende con garantía» of D11 is gone.
     */
    public record PublicListingWarranty(UUID listingId, boolean active, Instant endsAt, Integer planMonths,
                                        List<ClaimComponent> components) {
    }

    public record IncludedView(UUID id, UUID listingId, IncludedWarrantyStatus status, BigDecimal surcharge,
                               String currency, int planMonths, String termsVersion, String checkoutUrl,
                               Instant paidAt, Instant certificationValidUntil, boolean sellsWithWarranty,
                               Instant soldAt, UUID contractId, Instant closedAt, String closeReason,
                               Instant createdAt) {
    }

    public record BackofficeIncluded(IncludedView included, UUID sellerId, UUID buyerId, String premiumStatus,
                                     BigDecimal premiumAmount, String premiumCurrency, Instant premiumDueAt,
                                     UUID premiumId) {
    }
}
