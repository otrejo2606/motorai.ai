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

/**
 * {@code equipment} (add-caracteristicas-vehiculo): absent keeps the declared equipment as it is (the declared data
 * step does not send it); present replaces the whole block.
 * <p>
 * {@code cantonCode} and {@code districtCode} (add-ubicacion-cercania) are optional: the canton (and district) of the
 * listing province; only the approximate reference point of the place is stored. On update, absent keeps the stored
 * place while the province does not change.
 * <p>
 * {@code acceptsTradeIn} and {@code condition} (add-busqueda-dinamica) belong to the listing data and are replaced on
 * every update, like {@code negotiable}: null means "not declared", so every client sends the stored values back.
 */
public record UpdateListingRequest(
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
        VehicleStock stock,
        @Pattern(regexp = "[1-7][0-9]{2}") String cantonCode,
        @Pattern(regexp = "[1-7][0-9]{4}") String districtCode) {

    /** Without canton nor district (add-ubicacion-cercania): the former shape of the request. */
    public UpdateListingRequest(BigDecimal price, String currency, Integer mileage,
                                Province province, Transmission transmission, String maintenanceHistory,
                                Boolean negotiable, String title, String description, ListingEquipmentRequest equipment,
                                Boolean acceptsTradeIn, String condition, ListingCategory category, VehicleStock stock) {
        this(price, currency, mileage, province, transmission, maintenanceHistory, negotiable, title, description,
                equipment, acceptsTradeIn, condition, category, stock, null, null);
    }
}
