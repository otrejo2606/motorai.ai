package ai.motoria.carservice.dto;

import ai.motoria.carservice.domain.MaintenanceKind;
import ai.motoria.carservice.domain.ServiceCategory;
import ai.motoria.carservice.domain.VehicleSize;
import ai.motoria.carservice.domain.WrapFinish;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Requests of «Servicios para su carro» (add-servicios-carro). No amount is ever taken from the client: prices come
 * from the service, the vehicle size, the pack or the accepted quote (design D3).
 */
public final class ServiceRequests {

    private ServiceRequests() {
    }

    /** The vehicle: a car of the customer's Mi Garaje, a published listing, or just a size. */
    public record VehicleRef(UUID garageCarId, UUID listingId, VehicleSize size) {
    }

    public record Book(@NotNull UUID serviceId, @NotNull Instant startsAt, @Valid VehicleRef vehicle, boolean mobile,
                       @Size(max = 300) String address) {
    }

    public record ServiceSlot(@NotNull UUID serviceId, @NotNull Instant startsAt, boolean mobile,
                              @Size(max = 300) String address) {
    }

    /** A mixed pack ({@code kitId}) or a product with its installation ({@code offerId}), in one charge. */
    public record Purchase(UUID kitId, UUID offerId, @Min(1) @Max(10) Integer quantity,
                           @NotEmpty @Size(max = 6) List<@Valid @NotNull ServiceSlot> services,
                           @Valid VehicleRef vehicle, LocalDate preferredDate) {
    }

    public record Cancel(@Size(max = 300) String reason) {
    }

    public record Rate(@Min(1) @Max(5) int rating, @Size(max = 500) String comment) {
    }

    public record CreateQuote(@NotNull ServiceCategory category, UUID serviceId,
                              @NotBlank @Size(min = 10, max = 1000) String description,
                              @Size(max = 6) List<@NotNull UUID> photos, @Valid VehicleRef vehicle,
                              @Pattern(regexp = "[0-9]{3,5}") String placeCode,
                              @Pattern(regexp = "#[0-9A-Fa-f]{6}") String wrapColorHex, WrapFinish wrapFinish,
                              UUID inspectionId, UUID findingId) {
    }

    public record AcceptQuote(@NotNull UUID quoteId, @NotNull Instant startsAt) {
    }

    public record Answer(@NotNull @DecimalMin("1000") @DecimalMax("50000000") BigDecimal price,
                         @Min(1) @Max(90) int workDays, @Size(max = 200) String warranty,
                         @Size(max = 500) String note) {
    }

    public record Decline(@Size(max = 500) String note) {
    }

    public record Color(@NotBlank @Pattern(regexp = "#[0-9A-Fa-f]{6}") String hex, @NotBlank @Size(max = 40) String name) {
    }

    public record SaveService(UUID partnerId, @NotNull ServiceCategory category,
                              @NotBlank @Size(max = 120) String title, @Size(max = 400) String summary,
                              @Size(max = 8) List<@Size(max = 120) String> includes,
                              @Size(max = 200) String warranty, @Min(15) @Max(43200) int durationMinutes,
                              Map<VehicleSize, @DecimalMin("1") @DecimalMax("50000000") BigDecimal> prices,
                              boolean mobileAvailable, @DecimalMin("0") @DecimalMax("200000") BigDecimal mobileSurcharge,
                              @Size(max = 24) List<@Valid @NotNull Color> colors,
                              @Size(max = 3) List<@NotNull WrapFinish> finishes,
                              @Size(max = 10) List<@Size(max = 40) String> installCategories,
                              @Min(0) @Max(9999) int sortOrder, MaintenanceKind maintenanceKind) {
    }

    public record SaveSettings(Map<ServiceCategory, @DecimalMin("0") @DecimalMax("50") BigDecimal> commissionPct,
                               @NotNull @DecimalMin("0") @DecimalMax("50") BigDecimal defaultCommissionPct,
                               @Min(1) @Max(168) int quoteResponseHours, @Min(1) @Max(300) int quoteRadiusKm,
                               @Min(1) @Max(10) int quoteMaxPartners,
                               @NotNull @DecimalMin("0") @DecimalMax("25") BigDecimal sellerDiscountPct,
                               @Size(max = 600) String tintInfoText, @Size(max = 300) String tintInfoSource) {
    }
}
