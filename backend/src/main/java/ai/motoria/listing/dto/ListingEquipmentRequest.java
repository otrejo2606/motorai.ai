package ai.motoria.listing.dto;

import ai.motoria.listing.domain.ListingEquipmentPolicy;
import ai.motoria.listing.domain.VehicleFeatureCatalog;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Equipment block of POST /listings and PUT /listings/{id} (add-caracteristicas-vehiculo, design D4). It travels as a
 * whole: when {@code equipment} is absent the stored block is kept; when present it replaces every field (null =
 * not declared).
 * <p>
 * Catalog values are strings so that an unknown code gives a stable error code (HTTP 400): {@code features} are
 * {@code VehicleFeature} codes and the single-choice fields are the names of {@code BodyType}, {@code Drivetrain},
 * {@code VehicleUsage}, {@code CargoBodyType}, {@code CabType}, {@code VehicleColor}, {@code InteriorColor} and
 * {@code VehicleOrigin}. {@code taxPaid} (marchamo) and {@code inspectionCurrent} (RTV) are declared by the seller.
 */
public record ListingEquipmentRequest(
        @Size(max = 100) List<@NotNull @Size(max = 60) String> features,
        @Size(max = VehicleFeatureCatalog.EXTRA_MAX_LENGTH) String featuresExtra,
        Boolean taxPaid,
        Boolean inspectionCurrent,
        @Size(max = 40) String bodyType,
        @Size(max = 40) String drivetrain,
        @Size(max = 40) String usage,
        @Size(max = 40) String cargoBodyType,
        @Min(ListingEquipmentPolicy.CARGO_CAPACITY_MIN) @Max(ListingEquipmentPolicy.CARGO_CAPACITY_MAX) Integer cargoCapacityKg,
        @Min(ListingEquipmentPolicy.AXLES_MIN) @Max(ListingEquipmentPolicy.AXLES_MAX) Integer axles,
        @Size(max = 40) String cabType,
        @Min(ListingEquipmentPolicy.DOORS_MIN) @Max(ListingEquipmentPolicy.DOORS_MAX) Integer doors,
        @Min(ListingEquipmentPolicy.SEATS_MIN) @Max(ListingEquipmentPolicy.SEATS_MAX) Integer seats,
        @Size(max = 40) String exteriorColor,
        @Size(max = 40) String interiorColor,
        @Min(ListingEquipmentPolicy.DISPLACEMENT_MIN) @Max(ListingEquipmentPolicy.DISPLACEMENT_MAX) Integer engineDisplacementCc,
        @Min(ListingEquipmentPolicy.CYLINDERS_MIN) @Max(ListingEquipmentPolicy.CYLINDERS_MAX) Integer cylinders,
        @Size(max = 40) String origin,
        @Min(ListingEquipmentPolicy.ELECTRIC_RANGE_MIN) @Max(ListingEquipmentPolicy.ELECTRIC_RANGE_MAX) Integer electricRangeKm) {
}
