package ai.motoria.listing.dto;

import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.VehicleStock;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Design D9 and D9.1: title and description may be empty while the listing is a DRAFT; they are required when it
 * goes to review. Registry data (brand, model, year, fuel) is prefilled from the vehicle and cannot be declared.
 * {@code currency} is optional (CRC or USD, default from configuration).
 * <p>
 * {@code equipment} (add-caracteristicas-vehiculo) replaces the former free list {@code declaredEquipment}: catalog
 * toggles, extra text, marchamo, RTV and technical sheet. Optional; absent means "nothing declared yet".
 * <p>
 * {@code acceptsTradeIn} and {@code condition} (add-busqueda-dinamica) are declared with the listing data; null means
 * "not declared". {@code condition} is a {@code VehicleCondition} code (unknown gives {@code LISTING_CONDITION_UNKNOWN}).
 */
public record CreateListingRequest(
        @NotNull UUID vehicleId,
        @NotNull @DecimalMin(value = "0.0", inclusive = false) BigDecimal price,
        @Pattern(regexp = "CRC|USD") String currency,
        @NotNull @Min(0) @Max(2000000) Integer mileage,
        @NotNull Province province,
        @NotNull Transmission transmission,
        @Size(max = 2000) String maintenanceHistory,
        Boolean negotiable,
        @Size(max = 120) String title,
        @Size(max = 1024) String description,
        @Valid ListingEquipmentRequest equipment,
        Boolean acceptsTradeIn,
        @Size(max = 20) String condition,
        ListingCategory category,
        VehicleStock stock) {
}
