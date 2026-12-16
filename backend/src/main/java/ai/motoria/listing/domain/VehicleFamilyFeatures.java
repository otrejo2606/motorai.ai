package ai.motoria.listing.domain;

import java.util.EnumSet;
import java.util.Set;

import static ai.motoria.listing.domain.VehicleFeature.*;

/**
 * Which equipment applies to each vehicle family (add-motos-cuadraciclos). Cars keep the whole catalog except the
 * motorcycle and ATV only codes; motorcycles and ATVs only get the codes listed here. The frontend keeps the same sets
 * in {@code FEATURE_FAMILIES} of {@code @motoria/api}; {@code FrontendEquipmentCatalogSyncTest} compares them.
 */
public final class VehicleFamilyFeatures {

    /** Codes that make sense on a motorcycle or an ATV but never on a car. */
    public static final Set<VehicleFeature> NOT_FOR_CARS = EnumSet.of(
            WINDSHIELD, HEATED_GRIPS, PASSENGER_BACKREST, UNDERSEAT_STORAGE, CENTER_STAND,
            COMBINED_BRAKES, FRONT_DISC_BRAKE, REAR_DISC_BRAKE,
            ELECTRIC_START, KICK_START, FUEL_INJECTION, LIQUID_COOLING, QUICKSHIFTER, SLIPPER_CLUTCH,
            TOP_CASE, SIDE_CASES, ENGINE_GUARDS, HAND_GUARDS, PHONE_MOUNT, CARGO_RACKS);

    public static final Set<VehicleFeature> MOTORCYCLE_FEATURES = EnumSet.of(
            KEYLESS_ENTRY, CRUISE_CONTROL, WINDSHIELD, HEATED_GRIPS, PASSENGER_BACKREST, UNDERSEAT_STORAGE, CENTER_STAND,
            BLUETOOTH, USB_PORTS, GPS_NAVIGATION, DIGITAL_CLUSTER, TRIP_COMPUTER, TOUCHSCREEN,
            ABS_BRAKES, TRACTION_CONTROL, ALARM, IMMOBILIZER, TIRE_PRESSURE_MONITOR,
            COMBINED_BRAKES, FRONT_DISC_BRAKE, REAR_DISC_BRAKE,
            ALLOY_WHEELS, LED_LIGHTS, FOG_LIGHTS,
            DRIVE_MODES, ELECTRIC_START, KICK_START, FUEL_INJECTION, LIQUID_COOLING, QUICKSHIFTER, SLIPPER_CLUTCH,
            AUXILIARY_LIGHTS, PERFORMANCE_EXHAUST, ECU_TUNE, PAINT_PROTECTION_FILM, CERAMIC_COATING, GPS_TRACKER,
            SEAT_COVERS, TOP_CASE, SIDE_CASES, ENGINE_GUARDS, HAND_GUARDS, PHONE_MOUNT,
            SINGLE_OWNER, DEALER_MAINTENANCE, FACTORY_WARRANTY, TWO_KEYS, OWNER_MANUALS, PURCHASE_INVOICE);

    public static final Set<VehicleFeature> ATV_FEATURES = EnumSet.of(
            WINDSHIELD, HEATED_GRIPS,
            RADIO, BLUETOOTH, USB_PORTS, GPS_NAVIGATION, DIGITAL_CLUSTER,
            ALARM, IMMOBILIZER, FRONT_DISC_BRAKE, REAR_DISC_BRAKE,
            ALLOY_WHEELS, LED_LIGHTS,
            DIFFERENTIAL_LOCK, DRIVE_MODES, POWER_STEERING, ELECTRIC_START, FUEL_INJECTION, LIQUID_COOLING,
            SNORKEL, WINCH, LIFT_KIT, ALL_TERRAIN_TIRES, REINFORCED_BUMPER, BULL_BAR, SKID_PLATES, LED_LIGHT_BAR,
            AUXILIARY_LIGHTS, ROLL_BAR, FENDER_FLARES, TOW_HITCH, PERFORMANCE_EXHAUST, ECU_TUNE, GPS_TRACKER,
            SEAT_COVERS, HAND_GUARDS, PHONE_MOUNT, CARGO_RACKS,
            SINGLE_OWNER, DEALER_MAINTENANCE, FACTORY_WARRANTY, TWO_KEYS, OWNER_MANUALS, PURCHASE_INVOICE);

    private VehicleFamilyFeatures() {
    }

    public static boolean applies(VehicleFeature feature, ListingCategory category) {
        return switch (ListingCategory.orCar(category).family()) {
            case MOTORCYCLE -> MOTORCYCLE_FEATURES.contains(feature);
            case ATV -> ATV_FEATURES.contains(feature);
            default -> !NOT_FOR_CARS.contains(feature);
        };
    }
}
