package ai.motoria.listing.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.domain.BodyType;
import ai.motoria.listing.domain.CabType;
import ai.motoria.listing.domain.CargoBodyType;
import ai.motoria.listing.domain.DeclaredEquipment;
import ai.motoria.listing.domain.Drivetrain;
import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.InteriorColor;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.ListingEquipmentPolicy;
import ai.motoria.listing.domain.TechnicalSpecs;
import ai.motoria.listing.domain.VehicleColor;
import ai.motoria.listing.domain.VehicleFeatureCatalog;
import ai.motoria.listing.domain.VehicleOrigin;
import ai.motoria.listing.domain.VehicleUsage;
import ai.motoria.listing.dto.ListingEquipmentRequest;
import ai.motoria.listing.exception.ListingErrorCodes;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the equipment block of a request into the domain block and checks it (add-caracteristicas-vehiculo, design D4
 * and D10): unknown feature codes, repeated codes, unknown single-choice values, out-of-range numbers and values that
 * do not apply to the vehicle give HTTP 400 with a stable code. Nothing is stored when it fails.
 */
final class ListingEquipmentResolver {

    private ListingEquipmentResolver() {
    }

    /**
     * @param fuel fuel of the listing (copied from the registry); it decides whether the electric block applies
     */
    static DeclaredEquipment resolve(ListingEquipmentRequest request, Fuel fuel) {
        return resolve(request, fuel, ListingCategory.CAR);
    }

    static DeclaredEquipment resolve(ListingEquipmentRequest request, Fuel fuel, ListingCategory category) {
        List<String> unknownFields = new ArrayList<>();
        TechnicalSpecs specs = new TechnicalSpecs(
                parse(BodyType.class, "bodyType", request.bodyType(), unknownFields),
                parse(Drivetrain.class, "drivetrain", request.drivetrain(), unknownFields),
                parse(VehicleUsage.class, "usage", request.usage(), unknownFields),
                parse(CargoBodyType.class, "cargoBodyType", request.cargoBodyType(), unknownFields),
                request.cargoCapacityKg(),
                request.axles(),
                parse(CabType.class, "cabType", request.cabType(), unknownFields),
                request.doors(),
                request.seats(),
                parse(VehicleColor.class, "exteriorColor", request.exteriorColor(), unknownFields),
                parse(InteriorColor.class, "interiorColor", request.interiorColor(), unknownFields),
                request.engineDisplacementCc(),
                request.cylinders(),
                parse(VehicleOrigin.class, "origin", request.origin(), unknownFields),
                request.electricRangeKm());
        if (!unknownFields.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_SPEC_VALUE_UNKNOWN,
                    "Unknown technical sheet value", unknownFields);
        }
        DeclaredEquipment equipment = new DeclaredEquipment(
                VehicleFeatureCatalog.resolve(request.features()),
                VehicleFeatureCatalog.checkExtra(request.featuresExtra()),
                request.taxPaid(),
                request.inspectionCurrent(),
                specs);
        ListingEquipmentPolicy.check(equipment, fuel, category);
        return equipment;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String field, String value, List<String> unknownFields) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim();
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(normalized)) {
                return constant;
            }
        }
        unknownFields.add(field);
        return null;
    }
}
