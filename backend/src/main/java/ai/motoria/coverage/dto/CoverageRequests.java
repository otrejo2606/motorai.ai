package ai.motoria.coverage.dto;

import ai.motoria.coverage.domain.ClaimComponent;
import ai.motoria.coverage.domain.ClaimStatus;
import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.LineStatus;
import ai.motoria.coverage.domain.PartnerType;
import ai.motoria.coverage.domain.ReconciliationStatus;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.RuleEvent;
import ai.motoria.coverage.domain.RuleMode;
import ai.motoria.coverage.domain.RvScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Requests of add-respaldo-aliados. */
public final class CoverageRequests {

    private CoverageRequests() {
    }

    /**
     * A buyer asks a partner for insurance or a warranty. The vehicle comes from a Motoria listing, a delivered
     * verification report or an included warranty (upgrade). {@code consentAccepted} and {@code consentVersion} are the
     * specific consent for this product and partner. A warranty names the plan the buyer chose ({@code planMonths},
     * design D12) and, for a motorhome, whether it also asks for the living area ({@code rvScope}).
     */
    public record CreateRequest(
            @NotNull CoverageProduct product,
            @NotNull UUID partnerId,
            UUID listingId,
            UUID verificationOrderId,
            UUID upgradeContractId,
            boolean consentAccepted,
            @Size(max = 20) String consentVersion,
            @Min(1) @Max(60) Integer planMonths,
            RvScope rvScope,
            RequestOrigin origin) {

        public CreateRequest(CoverageProduct product, UUID partnerId, UUID listingId, UUID verificationOrderId,
                             UUID upgradeContractId, boolean consentAccepted, String consentVersion) {
            this(product, partnerId, listingId, verificationOrderId, upgradeContractId, consentAccepted,
                    consentVersion, null, null, null);
        }
    }

    /** A car registered by hand in «Mi Garaje» (it was not bought on Motoria nor verified here). */
    public record ManualVehicle(
            @NotBlank @Size(max = 12) String plate,
            @Size(max = 80) String brand,
            @Size(max = 80) String model,
            @Min(1950) @Max(2100) Integer year) {
    }

    /**
     * «Solicitar contacto de …» (design D13): the client authorizes sharing name, phone and the car with the insurance
     * broker. The car comes from the origin: a listing, an own report, a shared report (token), a certification report
     * (inspection) or «Mi Garaje» (any of those, or a car registered by hand).
     */
    public record BrokerContact(
            @NotNull RequestOrigin origin,
            UUID listingId,
            UUID verificationOrderId,
            @Size(max = 100) String reportToken,
            UUID inspectionId,
            @Valid ManualVehicle vehicle,
            boolean consentAccepted,
            @Size(max = 20) String consentVersion) {
    }

    public record ReportClaim(
            @NotNull UUID contractId,
            @NotNull ClaimComponent component,
            @NotBlank @Size(min = 10, max = 2000) String description,
            @NotNull @Min(0) @Max(2_000_000) Integer mileage,
            @Size(max = 6) List<UUID> photoIds) {
    }

    // ---------- Backoffice ----------

    public record SavePartner(
            @NotBlank @Size(max = 120) String name,
            @NotNull PartnerType type,
            @Size(max = 254) String contactEmail,
            @Size(max = 30) String whatsapp,
            @Size(max = 500) String portalUrl,
            @Size(max = 200) String claimsChannel,
            UUID bankId,
            boolean demo,
            boolean active,
            @Size(max = 60) String license) {

        public SavePartner(String name, PartnerType type, String contactEmail, String whatsapp, String portalUrl,
                           String claimsChannel, UUID bankId, boolean demo, boolean active) {
            this(name, type, contactEmail, whatsapp, portalUrl, claimsChannel, bankId, demo, active, null);
        }
    }

    public record SaveRule(
            @NotNull RuleEvent event,
            @NotNull RuleMode mode,
            @DecimalMin("0") BigDecimal amount,
            @DecimalMin("0") BigDecimal percent,
            @DecimalMin("0") BigDecimal minAmount,
            @DecimalMin("0") BigDecimal maxAmount,
            boolean deductAdvance) {
    }

    public record SaveAgreement(
            @NotNull UUID partnerId,
            @NotNull CoverageProduct product,
            @Size(max = 60) String reference,
            @NotNull LocalDate validFrom,
            LocalDate validUntil,
            @Min(1) @Max(365) Integer attributionDays,
            @Pattern(regexp = "CRC|USD") String currency,
            Instant signedAt,
            Instant complianceApprovedAt,
            @Size(max = 1000) String notes,
            boolean active,
            @Valid @Size(max = 6) List<SaveRule> rules) {
    }

    public record Transition(@NotNull RequestStatus to, @Size(max = 1000) String note) {
    }

    public record PartnerDecision(@NotBlank @Size(max = 1000) String note) {
    }

    public record PriorCustomer(boolean priorCustomer) {
    }

    public record AddOffer(
            @NotBlank @Size(max = 160) String label,
            @Size(max = 500) String coverages,
            @Min(1) @Max(60) Integer planMonths,
            @NotNull @DecimalMin("0") BigDecimal price,
            @DecimalMin("0") BigDecimal deductible,
            @NotNull @Pattern(regexp = "CRC|USD") String currency,
            Instant validUntil,
            @Size(max = 500) String documentUrl,
            @Size(max = 2000) String terms) {
    }

    /**
     * The partner issued the policy or activated the warranty (pilot: the operator copies the partner's data). A policy
     * also needs the issued document and the operator's confirmation that the dates match it (design D13).
     */
    public record Issue(
            @NotBlank @Size(max = 60) String number,
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            @NotBlank @Size(max = 200) String claimsChannel,
            @DecimalMin("0") BigDecimal premium,
            @Pattern(regexp = "CRC|USD") String currency,
            @Min(1) @Max(60) Integer planMonths,
            Set<ClaimComponent> components,
            @DecimalMin("0") BigDecimal maxClaimAmount,
            @Min(0) @Max(365) Integer waitingDays,
            @Min(0) @Max(100_000) Integer waitingKm,
            @Min(0) Integer startKm,
            @Min(0) Integer maxKm,
            @Size(max = 500) String documentUrl,
            Boolean datesVerified,
            @Size(max = 500) String loanInsuranceEvidence) {

        public Issue(String number, Instant startsAt, Instant endsAt, String claimsChannel, BigDecimal premium,
                     String currency, Integer planMonths, Set<ClaimComponent> components, BigDecimal maxClaimAmount,
                     Integer waitingDays, Integer waitingKm, Integer startKm, Integer maxKm) {
            this(number, startsAt, endsAt, claimsChannel, premium, currency, planMonths, components, maxClaimAmount,
                    waitingDays, waitingKm, startKm, maxKm, null, null, null);
        }

        public Issue(String number, Instant startsAt, Instant endsAt, String claimsChannel, BigDecimal premium,
                     String currency, Integer planMonths, Set<ClaimComponent> components, BigDecimal maxClaimAmount,
                     Integer waitingDays, Integer waitingKm, Integer startKm, Integer maxKm, String documentUrl,
                     Boolean datesVerified) {
            this(number, startsAt, endsAt, claimsChannel, premium, currency, planMonths, components, maxClaimAmount,
                    waitingDays, waitingKm, startKm, maxKm, documentUrl, datesVerified, null);
        }
    }

    public record Disburse(@NotNull @DecimalMin("0.01") BigDecimal amount, @NotNull @Pattern(regexp = "CRC|USD") String currency) {
    }

    public record MoveClaim(
            @NotNull ClaimStatus to,
            @Size(max = 1000) String note,
            @Size(max = 200) String clause,
            @DecimalMin("0") BigDecimal authorizedAmount,
            @DecimalMin("0") BigDecimal deductible,
            @Size(max = 160) String workshop,
            @Size(max = 1000) String preexistingAuthorization) {
    }

    public record Generate(@NotNull @Pattern(regexp = "^[0-9]{4}-(0[1-9]|1[0-2])$") String period, UUID partnerId) {
    }

    public record AnswerLine(@NotNull LineStatus status, @Size(max = 500) String note) {
    }

    public record MoveReconciliation(@NotNull ReconciliationStatus to, @Size(max = 1000) String note) {
    }

    // ---------- Included warranty (D11) ----------

    public record EnrollIncluded(@NotNull UUID listingId, @NotNull @DecimalMin("0.01") BigDecimal acceptedSurcharge,
                                 boolean termsAccepted) {
    }

    /** The sale of a listing with an included warranty: who bought it (profile e-mail) and when. */
    public record RegisterSale(@NotBlank @Size(max = 254) String buyerEmail, @NotNull Instant saleDate,
                               @Min(0) Integer mileage) {
    }
}
