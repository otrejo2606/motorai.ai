package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.exception.ListingErrorCodes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Ranges and coherence of the declared equipment (add-caracteristicas-vehiculo, design D10). The limits are also the
 * bean validation limits of {@code ListingEquipmentRequest} and the limits of the portal form.
 * <ul>
 *     <li>a number out of range gives {@code LISTING_SPEC_OUT_OF_RANGE} with the field names as details;</li>
 *     <li>commercial data (cargo body, capacity, axles, cab) when the commercial block does not apply, or an electric
 *     range when the fuel is not electric or plug-in hybrid, gives {@code LISTING_SPEC_NOT_APPLICABLE};</li>
 *     <li>a COMMERCIAL or ELECTRIC toggle outside its block, a cargo bed accessory ({@link #CARGO_BED_FEATURES})
 *     outside the commercial block, the weights and dimensions card ({@link #COMMERCIAL_DOCUMENT_FEATURES}) outside the
 *     commercial block, or REFRIGERATION_UNIT_WORKING without a REFRIGERATED body, gives
 *     {@code LISTING_FEATURE_NOT_APPLICABLE} with the codes as details.</li>
 * </ul>
 * Nothing is cleaned silently: the portal hides and clears what does not apply before sending.
 */
public final class ListingEquipmentPolicy {

    /**
     * Accessories of a cargo bed (design D25): they only apply when the commercial block applies, which a pickup body
     * opens. The other ACCESSORIES (off-road, sound, style) apply to any vehicle.
     */
    public static final Set<VehicleFeature> CARGO_BED_FEATURES =
            Collections.unmodifiableSet(EnumSet.of(VehicleFeature.BEDLINER, VehicleFeature.BED_COVER));

    /**
     * Paperwork of a commercial vehicle (add-busqueda-dinamica): the weights and dimensions card only applies when the
     * commercial block applies, although it belongs to the HISTORY category.
     */
    public static final Set<VehicleFeature> COMMERCIAL_DOCUMENT_FEATURES =
            Collections.unmodifiableSet(EnumSet.of(VehicleFeature.WEIGHT_CARD_CURRENT));

    public static final int CARGO_CAPACITY_MIN = 1;
    public static final int CARGO_CAPACITY_MAX = 60000;
    public static final int AXLES_MIN = 2;
    public static final int AXLES_MAX = 5;
    public static final int DOORS_MIN = 2;
    public static final int DOORS_MAX = 5;
    public static final int SEATS_MIN = 1;
    public static final int SEATS_MAX = 60;
    public static final int DISPLACEMENT_MIN = 50;
    public static final int DISPLACEMENT_MAX = 16000;
    public static final int CYLINDERS_MIN = 1;
    public static final int CYLINDERS_MAX = 16;
    public static final int ELECTRIC_RANGE_MIN = 1;
    public static final int ELECTRIC_RANGE_MAX = 1500;

    private ListingEquipmentPolicy() {
    }

    public static void check(DeclaredEquipment equipment, Fuel fuel) {
        check(equipment, fuel, ListingCategory.CAR);
    }

    /**
     * @param category kind of vehicle (add-motos-cuadraciclos, add-casas-rodantes): motorcycles, ATVs and RVs have
     *                 their own equipment, body types and a shorter technical sheet (no doors, interior color nor
     *                 commercial block; motorcycles have no drivetrain either)
     */
    public static void check(DeclaredEquipment equipment, Fuel fuel, ListingCategory category) {
        TechnicalSpecs specs = equipment.specs();
        checkRanges(specs);
        checkSpecsApply(specs, fuel, category);
        checkFeaturesApply(equipment.features(), specs, fuel, category);
    }

    static void checkRanges(TechnicalSpecs specs) {
        List<String> outOfRange = new ArrayList<>();
        outside(outOfRange, "cargoCapacityKg", specs.cargoCapacityKg(), CARGO_CAPACITY_MIN, CARGO_CAPACITY_MAX);
        outside(outOfRange, "axles", specs.axles(), AXLES_MIN, AXLES_MAX);
        outside(outOfRange, "doors", specs.doors(), DOORS_MIN, DOORS_MAX);
        outside(outOfRange, "seats", specs.seats(), SEATS_MIN, SEATS_MAX);
        outside(outOfRange, "engineDisplacementCc", specs.engineDisplacementCc(), DISPLACEMENT_MIN, DISPLACEMENT_MAX);
        outside(outOfRange, "cylinders", specs.cylinders(), CYLINDERS_MIN, CYLINDERS_MAX);
        outside(outOfRange, "electricRangeKm", specs.electricRangeKm(), ELECTRIC_RANGE_MIN, ELECTRIC_RANGE_MAX);
        if (!outOfRange.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_SPEC_OUT_OF_RANGE,
                    "A technical sheet value is out of range", outOfRange);
        }
    }

    static void checkSpecsApply(TechnicalSpecs specs, Fuel fuel) {
        checkSpecsApply(specs, fuel, ListingCategory.CAR);
    }

    static void checkSpecsApply(TechnicalSpecs specs, Fuel fuel, ListingCategory category) {
        List<String> notApplicable = new ArrayList<>();
        if (specs.bodyType() != null && !specs.bodyType().fits(category)) {
            notApplicable.add("bodyType");
        }
        if (!ListingCategory.orCar(category).isCarFamily()) {
            present(notApplicable, "doors", specs.doors());
            present(notApplicable, "interiorColor", specs.interiorColor());
            if (ListingCategory.orCar(category).family() == ListingCategory.MOTORCYCLE) {
                present(notApplicable, "drivetrain", specs.drivetrain());
            }
        }
        if (!commercialApplies(specs, category)) {
            present(notApplicable, "cargoBodyType", specs.cargoBodyType());
            present(notApplicable, "cargoCapacityKg", specs.cargoCapacityKg());
            present(notApplicable, "axles", specs.axles());
            present(notApplicable, "cabType", specs.cabType());
        }
        if (!TechnicalSpecs.electricApplies(fuel)) {
            present(notApplicable, "electricRangeKm", specs.electricRangeKm());
        }
        if (!notApplicable.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_SPEC_NOT_APPLICABLE,
                    "A technical sheet value does not apply to this vehicle", notApplicable);
        }
    }

    static void checkFeaturesApply(List<VehicleFeature> features, TechnicalSpecs specs, Fuel fuel) {
        checkFeaturesApply(features, specs, fuel, ListingCategory.CAR);
    }

    static void checkFeaturesApply(List<VehicleFeature> features, TechnicalSpecs specs, Fuel fuel,
                                   ListingCategory category) {
        List<String> notApplicable = new ArrayList<>();
        for (VehicleFeature feature : features) {
            if (!applies(feature, specs, fuel, category)) {
                notApplicable.add(feature.name());
            }
        }
        if (!notApplicable.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_FEATURE_NOT_APPLICABLE,
                    "A vehicle feature does not apply to this vehicle", notApplicable);
        }
    }

    public static boolean applies(VehicleFeature feature, TechnicalSpecs specs, Fuel fuel) {
        return applies(feature, specs, fuel, ListingCategory.CAR);
    }

    public static boolean applies(VehicleFeature feature, TechnicalSpecs specs, Fuel fuel, ListingCategory category) {
        if (!VehicleFamilyFeatures.applies(feature, category)) {
            return false;
        }
        if (!ListingCategory.orCar(category).isCarFamily()) {
            return feature.getCategory() != VehicleFeatureCategory.COMMERCIAL
                    && (feature.getCategory() != VehicleFeatureCategory.ELECTRIC || TechnicalSpecs.electricApplies(fuel));
        }
        if (feature == VehicleFeature.REFRIGERATION_UNIT_WORKING) {
            return specs.commercialApplies() && specs.cargoBodyType() == CargoBodyType.REFRIGERATED;
        }
        if (CARGO_BED_FEATURES.contains(feature) || COMMERCIAL_DOCUMENT_FEATURES.contains(feature)) {
            return specs.commercialApplies();
        }
        return switch (feature.getCategory()) {
            case COMMERCIAL -> specs.commercialApplies();
            case ELECTRIC -> TechnicalSpecs.electricApplies(fuel);
            default -> true;
        };
    }

    /** The commercial block never applies to motorcycles, ATVs and RVs. */
    public static boolean commercialApplies(TechnicalSpecs specs, ListingCategory category) {
        return ListingCategory.orCar(category).isCarFamily() && specs.commercialApplies();
    }

    private static void outside(List<String> fields, String field, Integer value, int min, int max) {
        if (value != null && (value < min || value > max)) {
            fields.add(field);
        }
    }

    private static void present(List<String> fields, String field, Object value) {
        if (value != null) {
            fields.add(field);
        }
    }
}
