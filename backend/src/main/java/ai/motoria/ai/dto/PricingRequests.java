package ai.motoria.ai.dto;

import ai.motoria.ai.domain.BuyerPriority;
import ai.motoria.ai.domain.BuyerUsage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Request bodies of add-comparador-precio (design D10). Listing codes (body type, fuel, transmission, features) are
 * checked only against their pattern: the ai module does not own those catalogs and an unknown code matches nothing.
 */
public final class PricingRequests {

    /** Pattern of an enumeration code of the listing catalogs. */
    public static final String CODE = "[A-Z][A-Z0-9_]{1,39}";

    private PricingRequests() {
    }

    /**
     * Buyer assistant. {@code currency} defaults to the listing default currency.
     */
    public record Recommend(
            @NotNull @Positive BigDecimal budgetMax,
            @PositiveOrZero BigDecimal budgetMin,
            @Pattern(regexp = "[A-Z]{3}") String currency,
            @NotNull BuyerUsage usage,
            @Size(max = 6) List<@NotNull BuyerPriority> priorities,
            @Size(max = 14) List<@NotNull @Pattern(regexp = CODE) String> bodyTypes,
            @Size(max = 7) List<@NotNull @Pattern(regexp = CODE) String> fuels,
            @Size(max = 4) List<@NotNull @Pattern(regexp = CODE) String> transmissions,
            @Size(max = 10) List<@NotNull @Pattern(regexp = CODE) String> features,
            @Min(1950) @Max(2100) Integer minYear,
            @Min(0) @Max(2000000) Integer maxMileage,
            @Pattern(regexp = "es|en") String language) {
    }

    /**
     * Reference price loaded by an ADMIN. Mileage range: both or neither. {@code catalogModelCode} and
     * {@code catalogVersionCode} (add-catalogo-vehiculos) are optional, picked from the catalog: a version needs its
     * model, and both are checked against the active catalog (CATALOG_SELECTION_INVALID).
     */
    public record CreateReferencePrice(
            @Pattern(regexp = "[A-Z]{2}") String countryCode,
            @NotBlank @Size(max = 80) String brand,
            @NotBlank @Size(max = 80) String model,
            @NotNull @Min(1950) @Max(2100) Integer modelYear,
            @Size(max = 80) String versionLabel,
            @Min(0) @Max(2000000) Integer mileageMin,
            @Min(0) @Max(2000000) Integer mileageMax,
            @NotNull @Positive BigDecimal price,
            @NotNull @Pattern(regexp = "[A-Z]{3}") String currency,
            @NotBlank @Size(max = 200) String sourceName,
            @NotNull @PastOrPresent LocalDate sourceDate,
            @NotNull LocalDate validFrom,
            @NotNull LocalDate validUntil,
            @Size(max = 500) String notes,
            @Size(max = 120) String catalogModelCode,
            @Size(max = 160) String catalogVersionCode) {
    }

    /**
     * Bulk load of reference prices by an ADMIN (CSV import of the backoffice). At most 1000 rows per request; the
     * backoffice sends a larger file in sequential chunks of up to 1000 rows. {@code replaceSource}, when not blank,
     * retires first the active reference prices of that declared source (monthly refresh): the backoffice sends it
     * only with the first chunk, so the later chunks of the same file do not retire the rows the first one loaded.
     */
    public record ImportReferencePrices(
            @NotNull @Size(min = 1, max = 1000) List<@NotNull @Valid CreateReferencePrice> rows,
            @Size(max = 200) String replaceSource) {
    }

    /**
     * Consumption and maintenance loaded by an ADMIN: at least one of both; the currency goes with the maintenance.
     */
    public record CreateRunningCost(
            @Pattern(regexp = "[A-Z]{2}") String countryCode,
            @NotBlank @Size(max = 80) String brand,
            @NotBlank @Size(max = 80) String model,
            @NotNull @Min(1950) @Max(2100) Integer yearFrom,
            @NotNull @Min(1950) @Max(2100) Integer yearTo,
            @Positive @DecimalMax("999.99") BigDecimal kmPerLiter,
            @Positive BigDecimal maintenancePerYear,
            @Pattern(regexp = "[A-Z]{3}") String currency,
            @NotBlank @Size(max = 200) String sourceName,
            @NotNull @PastOrPresent LocalDate sourceDate,
            @Size(max = 500) String notes) {
    }

    /**
     * One line of the reference maintenance plan (add-costo-de-uso): of a brand and model (years optional) or of a
     * segment by vehicle size, never both. At least one interval; the range of cost with its currency and source.
     */
    public record CreateMaintenancePlan(
            @Pattern(regexp = "[A-Z]{2}") String countryCode,
            @Size(max = 80) String brand,
            @Size(max = 80) String model,
            @Pattern(regexp = "COMPACT|SEDAN|SUV|LARGE|VAN") String vehicleSize,
            @Min(1950) @Max(2100) Integer yearFrom,
            @Min(1950) @Max(2100) Integer yearTo,
            @NotBlank @Pattern(regexp = "OIL_CHANGE|BRAKE_PADS|TUNE_UP|ALIGNMENT_BALANCE|TRANSMISSION_FLUID|COOLANT"
                    + "|BATTERY|TIMING_BELT|AIR_CONDITIONING|SCHEDULED_SERVICE") String serviceKind,
            @Min(500) @Max(500000) Integer intervalKm,
            @Min(1) @Max(240) Integer intervalMonths,
            @NotNull @Positive BigDecimal costMin,
            @NotNull @Positive BigDecimal costMax,
            @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
            @NotBlank @Size(max = 200) String sourceName,
            @NotNull @PastOrPresent LocalDate sourceDate,
            @Size(max = 500) String notes) {
    }
}
