package ai.motoria.listing.dto;

import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CabType;
import ai.motoria.listing.domain.CargoBodyType;
import ai.motoria.listing.domain.Drivetrain;
import ai.motoria.listing.domain.InteriorColor;
import ai.motoria.listing.domain.VehicleColor;
import ai.motoria.listing.domain.VehicleFeature;
import ai.motoria.listing.domain.VehicleOrigin;
import ai.motoria.listing.domain.VehicleUsage;

import java.util.List;

/**
 * Declared equipment of a listing (add-caracteristicas-vehiculo). Public: everything here is declared by the seller,
 * never verified. {@code features} come in catalog order; null values mean "not declared".
 * {@code commercialApplies} and {@code electricApplies} tell the portal which blocks to show.
 */
public record ListingEquipmentResponse(
        List<VehicleFeature> features,
        String featuresExtra,
        Boolean taxPaid,
        Boolean inspectionCurrent,
        BodyType bodyType,
        Drivetrain drivetrain,
        VehicleUsage usage,
        CargoBodyType cargoBodyType,
        Integer cargoCapacityKg,
        Integer axles,
        CabType cabType,
        Integer doors,
        Integer seats,
        VehicleColor exteriorColor,
        InteriorColor interiorColor,
        Integer engineDisplacementCc,
        Integer cylinders,
        VehicleOrigin origin,
        Integer electricRangeKm,
        boolean commercialApplies,
        boolean electricApplies) {
}
