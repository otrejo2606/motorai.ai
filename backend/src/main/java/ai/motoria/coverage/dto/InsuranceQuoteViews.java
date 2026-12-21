package ai.motoria.coverage.dto;

import ai.motoria.coverage.domain.CostaRicaProvince;
import ai.motoria.coverage.domain.DeductiblePreference;
import ai.motoria.coverage.domain.HolderIdType;
import ai.motoria.coverage.domain.InsuranceCoverage;
import ai.motoria.coverage.domain.InsuranceQuoteStatus;
import ai.motoria.coverage.domain.InsuredVehicleType;
import ai.motoria.coverage.domain.RequestOrigin;
import ai.motoria.coverage.domain.RequestStatus;
import ai.motoria.coverage.domain.VehicleUse;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Views of the online insurance quote (add-respaldo-aliados, design D14). The identification is always masked. */
public final class InsuranceQuoteViews {

    private InsuranceQuoteViews() {
    }

    /**
     * Public settings: whether the online quote is on, its consent version, who quotes (Broker Nexus) and who advises
     * and formalizes (the broker, GSI). With {@code available} false the portal offers only the contact.
     */
    public record QuoteSettings(boolean available, String adapter, String consentVersion, String platformName,
                                String advisorName, String advisorLicense) {
    }

    public record VehicleView(String plate, String brand, String model, Integer year, InsuredVehicleType type,
                              VehicleUse use, BigDecimal insuredValue, String currency) {
    }

    public record HolderView(String name, HolderIdType idType, String idMasked, CostaRicaProvince province,
                             String phone, String email) {
    }

    public record OptionView(UUID id, String insurer, String product, BigDecimal annualPremium,
                             BigDecimal monthlyPremium, String currency, List<InsuranceCoverage> coverages,
                             String deductible, String conditions, Instant validUntil, boolean valid,
                             boolean chosen) {
    }

    /**
     * After the choice: the request (MOT-XXXXX) the broker formalizes, and whether the policy is in force (only with
     * number, verified dates and document).
     */
    public record Formalization(UUID requestId, String requestCode, RequestStatus status, boolean policyInForce) {
    }

    public record QuoteView(UUID id, String code, InsuranceQuoteStatus status, RequestOrigin origin,
                            UUID listingId, VehicleView vehicle, HolderView holder,
                            List<InsuranceCoverage> coverages, DeductiblePreference deductible,
                            Instant requestedAt, Instant quotedAt, Instant validUntil, List<OptionView> options,
                            UUID chosenOptionId, Instant chosenAt, String failureReason,
                            Formalization formalization, String advisorName, String advisorLicense,
                            String platformName) {
    }

    /** What the portal can prefill from the listing, the report or «Mi Garaje» and from the profile. */
    public record Prefill(RequestOrigin origin, VehicleView vehicle, HolderView holder, String vehicleKey) {
    }

    public record BackofficeQuote(QuoteView quote, UUID clientId, String adapter, String externalReference,
                                  String consentVersion, Instant consentedAt, Instant dataReducedAt,
                                  List<CoverageViews.TimelineEntry> timeline) {
    }

    /** Tray counts and the funnel of the online quote: quotes, chosen and policies in force. */
    public record QuoteCounts(Map<InsuranceQuoteStatus, Long> byStatus, QuoteFunnel funnel) {
    }

    public record QuoteFunnel(long quotes, long quoted, long chosen, long policies) {
    }
}
