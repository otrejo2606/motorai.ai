package ai.motoria.ai.dto;

import ai.motoria.ai.service.PricingParameters;
import ai.motoria.ai.service.RecommendationParameters;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Responses of add-comparador-precio (design D10). Enumerations travel as their code; the portals translate them.
 */
public final class PricingViews {

    private PricingViews() {
    }

    /**
     * One listing of the «Comparación de precios» as an anonymous point: nothing identifies the listing, the vehicle
     * nor the seller.
     *
     * @param price     in colones (converted with the exchange rate in force when the listing is in dollars)
     * @param converted the listing is priced in another currency and was converted
     */
    public record MarketPoint(BigDecimal price, Integer modelYear, Integer mileage, boolean converted) {
    }

    /**
     * Points of the scatter charts «Por año» and «Por kilometraje» (add-informe-vehiculo).
     *
     * @param status       OK, or INSUFFICIENT_DATA when fewer than {@code minSample} comparables exist (no points)
     * @param currency     always CRC
     * @param count        comparables found (also when they were not enough)
     * @param converted    comparables whose price was converted from dollars
     * @param exchangeRate colones per dollar used; null when nothing was converted
     * @param subject      this listing; null when its price cannot be expressed in colones
     */
    public record MarketPoints(String status, String currency, String brand, String model, Integer yearFrom,
                               Integer yearTo, int count, int minSample, int converted, BigDecimal exchangeRate,
                               MarketPoint subject, List<MarketPoint> points) {
    }

    /**
     * PUBLIC view: it says how many reference prices weighed in ({@code referenceCount}) but never the name of the
     * source they were imported from ({@code ai.reference_price.source_name}); that name is only for the backoffice
     * (reference prices admin and the recorded inference).
     *
     * <p>Fair price of a listing. {@code low}, {@code center}, {@code high}, {@code position} and {@code deviation} are null
     * when {@code status} is INSUFFICIENT_DATA or NO_DATA; {@code confidence} and {@code confidenceLevel} are always
     * present.
     */
    public record FairPrice(
            UUID listingId,
            UUID inferenceId,
            String status,
            String currency,
            BigDecimal price,
            BigDecimal low,
            BigDecimal center,
            BigDecimal high,
            BigDecimal confidence,
            String confidenceLevel,
            String position,
            BigDecimal deviation,
            int ownComparables,
            int soldComparables,
            int referenceCount,
            BigDecimal referenceWeight,
            int minComparables,
            List<Factor> factors,
            String modelVersion,
            Instant computedAt) {
    }

    /**
     * @param impact       signed fraction (0.05 = 5 % more); null for descriptive factors
     * @param marketValue  median of the comparables; for REFERENCE_PRICES, the weight of the reference prices
     */
    public record Factor(String code, BigDecimal impact, BigDecimal subjectValue, BigDecimal marketValue,
                         Integer count) {
    }

    /** Card of a listing in the comparables, the comparator and the assistant. */
    public record ListingCard(
            UUID id,
            String status,
            String title,
            String brand,
            String model,
            Integer modelYear,
            Integer mileage,
            BigDecimal price,
            String currency,
            String bodyType,
            String fuel,
            String transmission,
            String province,
            String trustLevel,
            String certificationLevel,
            String coverPhotoUrl,
            boolean sponsored) {
    }

    /** Criteria used to pick the alternatives, shown to the buyer. */
    public record Criteria(
            String category,
            String bodyType,
            String currency,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Integer yearFrom,
            Integer yearTo,
            Integer minMileage,
            Integer maxMileage,
            int limit,
            String rulesVersion) {
    }

    public record Comparables(UUID listingId, Criteria criteria, List<ListingCard> items) {
    }

    /** Damages of the inspection behind a valid certificate; absent (null) when the listing has none. */
    public record Damages(int minor, int moderate, int severe, int structural, int total) {
    }

    /**
     * Consumption and yearly maintenance; absent (null) when there is no data. The consumption is the one an ADMIN
     * loaded or, without it, the reference of the EPA matched by levels (add-costo-de-uso); the yearly maintenance is
     * only the one an ADMIN loaded.
     *
     * @param sourceName        source the ADMIN declared; null when only the EPA reference exists
     * @param consumptionSource ADMIN or EPA; null without consumption
     * @param approximate       the EPA figure is of an approximate version (not the very year, engine or gearbox)
     */
    public record RunningCostData(BigDecimal kmPerLiter, BigDecimal maintenancePerYear, String currency,
                                  String sourceName, LocalDate sourceDate, String consumptionSource,
                                  boolean approximate) {
    }

    /**
     * Reference consumption of a listing (add-costo-de-uso).
     *
     * @param source        ADMIN (loaded in the backoffice with its source) or EPA (US EPA tests, equivalent version)
     * @param matchLevel    EXACT, NO_TRANSMISSION, NO_DISPLACEMENT or NEAREST_YEAR for EPA; null for ADMIN
     * @param approximate   the figure is of an approximate version; always false for ADMIN
     * @param referenceYear model year of the figures; null for ADMIN
     * @param variants      versions averaged; 1 for ADMIN
     * @param cityKml       km per liter; city and highway are null for ADMIN, all three for an electric vehicle
     * @param cityL100      liters per 100 km of the same figures
     * @param kwhPer100Km   electricity; null for a vehicle without plug
     * @param sourceName    source declared by the ADMIN; null for EPA
     */
    public record Consumption(String source, String matchLevel, boolean approximate, Integer referenceYear,
                              int variants, BigDecimal cityKml, BigDecimal highwayKml, BigDecimal combinedKml,
                              BigDecimal cityL100, BigDecimal highwayL100, BigDecimal combinedL100,
                              BigDecimal kwhPer100Km, String sourceName, LocalDate sourceDate) {
    }

    /**
     * Estimated fuel cost with its assumptions: the price per unit the operator configured (with the date it is in
     * force since) and the yearly distance assumed.
     *
     * @param fuel GASOLINE, DIESEL or ELECTRICITY
     * @param unit LITER or KWH
     */
    public record FuelCostEstimate(String fuel, BigDecimal pricePerUnit, String unit, String currency,
                                   LocalDate priceDate, String priceSource, int annualKm, BigDecimal monthly,
                                   BigDecimal yearly) {
    }

    /** What the allied workshops charge for a kind of maintenance, for the size of the vehicle. */
    public record MaintenanceServicePrice(String kind, BigDecimal min, BigDecimal median, BigDecimal max,
                                          int workshops, String currency) {
    }

    /**
     * A line of the reference plan an ADMIN loaded.
     *
     * @param scope MODEL (of this brand and model) or SEGMENT (of the vehicle size)
     */
    public record MaintenancePlanLine(String kind, Integer intervalKm, Integer intervalMonths, BigDecimal costMin,
                                      BigDecimal costMax, String currency, String scope, String sourceName,
                                      LocalDate sourceDate) {
    }

    /** Yearly maintenance an ADMIN loaded for the model ({@code ai.running_cost}). */
    public record YearlyMaintenance(BigDecimal amount, String currency, String sourceName, LocalDate sourceDate) {
    }

    /**
     * «Mantenimiento estimado por servicio».
     *
     * @param vehicleSize  size the workshop prices are for; null when the body has no size
     * @param minWorkshops workshops a kind needs to be shown
     * @param services     prices of the allied workshops, only the kinds with enough workshops
     * @param withheld     kinds with some price but not enough workshops yet
     * @param plan         reference plan of the ADMIN (of the model, else of the segment); empty when not loaded
     * @param yearly       yearly maintenance of the ADMIN; null when not loaded
     */
    public record Maintenance(String vehicleSize, int minWorkshops, List<MaintenanceServicePrice> services,
                              int withheld, List<MaintenancePlanLine> plan, YearlyMaintenance yearly) {
    }

    /**
     * «Costo de uso estimado» of a published listing. Every part is absent (null or empty) when Motoria has no data:
     * nothing is estimated without a source.
     */
    public record OwnershipCost(UUID listingId, String fuel, Consumption consumption, FuelCostEstimate fuelCost,
                                Maintenance maintenance) {
    }

    /** Values in force of «Costo de uso estimado», read only (they are configuration of the deployment). */
    public record OwnershipCostConfig(int annualKm, String currency, BigDecimal gasolinePrice,
                                      BigDecimal dieselPrice, BigDecimal electricityKwhPrice, LocalDate priceDate,
                                      String priceSource) {
    }

    public record MaintenancePlanView(
            UUID id,
            String countryCode,
            String brand,
            String model,
            String vehicleSize,
            Integer yearFrom,
            Integer yearTo,
            String serviceKind,
            Integer intervalKm,
            Integer intervalMonths,
            BigDecimal costMin,
            BigDecimal costMax,
            String currency,
            String sourceName,
            LocalDate sourceDate,
            String notes,
            boolean active,
            Instant createdAt,
            String createdBy,
            Instant deactivatedAt,
            String deactivatedBy) {
    }

    /**
     * One column of the side-by-side comparison. Insurance and credit depend on F4 and F6: their status is
     * NOT_AVAILABLE_YET and no figure is given.
     */
    public record ComparisonColumn(
            ListingCard listing,
            String drivetrain,
            Integer doors,
            Integer seats,
            Integer engineDisplacementCc,
            String origin,
            String condition,
            Boolean taxPaid,
            Boolean inspectionCurrent,
            boolean negotiable,
            List<String> features,
            Damages damages,
            FairPrice fairPrice,
            RunningCostData runningCost,
            String insuranceStatus,
            String creditStatus) {
    }

    public record Comparison(List<ComparisonColumn> columns) {
    }

    public record RecommendedItem(
            int rank,
            ListingCard listing,
            List<String> pros,
            List<String> cons,
            String explanation,
            String pricePosition,
            String confidenceLevel,
            BigDecimal fairLow,
            BigDecimal fairHigh,
            boolean sponsored) {
    }

    /**
     * @param explanationSource MODEL when the language model's text passed validation, TEMPLATE otherwise
     */
    public record Recommendation(
            UUID inferenceId,
            String explanationSource,
            String summary,
            List<RecommendedItem> items,
            int candidatesConsidered,
            String rulesVersion) {
    }

    public record ReferencePriceView(
            UUID id,
            String countryCode,
            String brand,
            String model,
            int modelYear,
            String versionLabel,
            Integer mileageMin,
            Integer mileageMax,
            BigDecimal price,
            String currency,
            String sourceName,
            LocalDate sourceDate,
            LocalDate validFrom,
            LocalDate validUntil,
            String notes,
            boolean active,
            Instant createdAt,
            String createdBy,
            Instant deactivatedAt,
            String deactivatedBy,
            String catalogModelCode,
            String catalogVersionCode) {
    }

    /**
     * Result of a bulk load of reference prices: rows created and previous rows of the replaced source retired.
     * {@code errors} is empty on success: a load with any invalid row is refused whole (HTTP 400
     * REFERENCE_PRICE_IMPORT_INVALID, one detail per problem as {@code "row N: problem"}).
     */
    public record ImportResult(int created, int deactivated, List<RowError> errors) {
    }

    /** Problems of one row of a bulk load; {@code row} counts from 1 within the request. */
    public record RowError(int row, String code, List<String> problems) {
    }

    public record RunningCostView(
            UUID id,
            String countryCode,
            String brand,
            String model,
            int yearFrom,
            int yearTo,
            BigDecimal kmPerLiter,
            BigDecimal maintenancePerYear,
            String currency,
            String sourceName,
            LocalDate sourceDate,
            String notes,
            boolean active,
            Instant createdAt,
            String createdBy,
            Instant deactivatedAt,
            String deactivatedBy) {
    }

    public record InferenceSummary(
            UUID id,
            String useCase,
            String status,
            String provider,
            String model,
            String promptVersion,
            UUID subjectRef,
            BigDecimal confidence,
            String errorCode,
            Instant createdAt,
            String createdBy) {
    }

    /** Everything recorded for one inference, as delivered (inputs by reference, output and explanation). */
    public record InferenceDetail(
            UUID id,
            String useCase,
            String status,
            String provider,
            String model,
            String promptVersion,
            UUID subjectRef,
            String inputRefs,
            String outputJson,
            BigDecimal confidence,
            String explanation,
            String errorCode,
            Long latencyMs,
            Integer inputTokens,
            Integer outputTokens,
            BigDecimal costUsd,
            Instant createdAt,
            String createdBy) {
    }

    /** Parameters in force, read only (owner gate 0.3 decides them in configuration). */
    public record Parameters(String country, PricingParameters pricing, RecommendationParameters recommendation,
                             String fairPriceModel, String comparableRules, String recommendationRules) {
    }
}
