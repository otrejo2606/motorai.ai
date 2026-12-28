package ai.motoria.listing.domain;

/**
 * Closed catalog of the equipment the seller can declare (add-caracteristicas-vehiculo, design D1). The code is what
 * the API exchanges and what {@code listing.listing.vehicle_features} stores; the label and the icon live in the
 * frontend ({@code features.CODE} in the i18n files and {@code FeatureIcon} in {@code @motoria/ui}).
 * <p>
 * The declaration order is the stable order of the API response. The frontend map {@code VEHICLE_FEATURE_CATALOG} of
 * {@code frontend/packages/api/src/equipment.ts} must keep the same codes, order and category:
 * {@code FrontendEquipmentCatalogSyncTest} compares both. Stored codes that are no longer in the catalog are ignored
 * when reading, so removing a code does not break old listings.
 */
public enum VehicleFeature {
    // Comfort
    AIR_CONDITIONING(VehicleFeatureCategory.COMFORT),
    AUTOMATIC_CLIMATE_CONTROL(VehicleFeatureCategory.COMFORT),
    DUAL_ZONE_CLIMATE_CONTROL(VehicleFeatureCategory.COMFORT),
    POWER_WINDOWS(VehicleFeatureCategory.COMFORT),
    POWER_MIRRORS(VehicleFeatureCategory.COMFORT),
    POWER_FOLDING_MIRRORS(VehicleFeatureCategory.COMFORT),
    CENTRAL_LOCKING(VehicleFeatureCategory.COMFORT),
    KEYLESS_ENTRY(VehicleFeatureCategory.COMFORT),
    PUSH_BUTTON_START(VehicleFeatureCategory.COMFORT),
    REMOTE_START(VehicleFeatureCategory.COMFORT),
    CRUISE_CONTROL(VehicleFeatureCategory.COMFORT),
    MULTIFUNCTION_STEERING_WHEEL(VehicleFeatureCategory.COMFORT),
    ADJUSTABLE_STEERING_WHEEL(VehicleFeatureCategory.COMFORT),
    POWER_SEATS(VehicleFeatureCategory.COMFORT),
    HEATED_SEATS(VehicleFeatureCategory.COMFORT),
    VENTILATED_SEATS(VehicleFeatureCategory.COMFORT),
    MEMORY_SEATS(VehicleFeatureCategory.COMFORT),
    LEATHER_UPHOLSTERY(VehicleFeatureCategory.COMFORT),
    SUNROOF(VehicleFeatureCategory.COMFORT),
    PANORAMIC_ROOF(VehicleFeatureCategory.COMFORT),
    POWER_TAILGATE(VehicleFeatureCategory.COMFORT),
    SUN_SHADES(VehicleFeatureCategory.COMFORT),
    // Added by add-busqueda-dinamica (gaps found in real listings of the local competition)
    REAR_DEFROSTER(VehicleFeatureCategory.COMFORT),
    // Motorcycles and ATVs (add-motos-cuadraciclos)
    WINDSHIELD(VehicleFeatureCategory.COMFORT),
    HEATED_GRIPS(VehicleFeatureCategory.COMFORT),
    PASSENGER_BACKREST(VehicleFeatureCategory.COMFORT),
    UNDERSEAT_STORAGE(VehicleFeatureCategory.COMFORT),
    CENTER_STAND(VehicleFeatureCategory.COMFORT),
    // Living area of an RV (add-casas-rodantes): kitchen, bathroom, water and the house power
    KITCHENETTE(VehicleFeatureCategory.LIVING),
    RV_FRIDGE(VehicleFeatureCategory.LIVING),
    RV_BATHROOM(VehicleFeatureCategory.LIVING),
    RV_SHOWER(VehicleFeatureCategory.LIVING),
    FRESH_WATER_TANK(VehicleFeatureCategory.LIVING),
    ROOF_AIR_CONDITIONER(VehicleFeatureCategory.LIVING),
    SOLAR_PANELS(VehicleFeatureCategory.LIVING),
    GENERATOR(VehicleFeatureCategory.LIVING),
    HOUSE_BATTERY(VehicleFeatureCategory.LIVING),
    SHORE_POWER(VehicleFeatureCategory.LIVING),
    LEVELING_JACKS(VehicleFeatureCategory.LIVING),
    // Technology and infotainment
    RADIO(VehicleFeatureCategory.TECHNOLOGY),
    TOUCHSCREEN(VehicleFeatureCategory.TECHNOLOGY),
    APPLE_CARPLAY(VehicleFeatureCategory.TECHNOLOGY),
    ANDROID_AUTO(VehicleFeatureCategory.TECHNOLOGY),
    BLUETOOTH(VehicleFeatureCategory.TECHNOLOGY),
    USB_PORTS(VehicleFeatureCategory.TECHNOLOGY),
    GPS_NAVIGATION(VehicleFeatureCategory.TECHNOLOGY),
    PREMIUM_SOUND(VehicleFeatureCategory.TECHNOLOGY),
    WIRELESS_CHARGER(VehicleFeatureCategory.TECHNOLOGY),
    DIGITAL_CLUSTER(VehicleFeatureCategory.TECHNOLOGY),
    HEAD_UP_DISPLAY(VehicleFeatureCategory.TECHNOLOGY),
    ONBOARD_WIFI(VehicleFeatureCategory.TECHNOLOGY),
    REAR_SCREENS(VehicleFeatureCategory.TECHNOLOGY),
    TRIP_COMPUTER(VehicleFeatureCategory.TECHNOLOGY),
    // Safety
    FRONT_AIRBAGS(VehicleFeatureCategory.SAFETY),
    SIDE_AIRBAGS(VehicleFeatureCategory.SAFETY),
    CURTAIN_AIRBAGS(VehicleFeatureCategory.SAFETY),
    ABS_BRAKES(VehicleFeatureCategory.SAFETY),
    STABILITY_CONTROL(VehicleFeatureCategory.SAFETY),
    TRACTION_CONTROL(VehicleFeatureCategory.SAFETY),
    HILL_START_ASSIST(VehicleFeatureCategory.SAFETY),
    HILL_DESCENT_CONTROL(VehicleFeatureCategory.SAFETY),
    ALARM(VehicleFeatureCategory.SAFETY),
    IMMOBILIZER(VehicleFeatureCategory.SAFETY),
    ISOFIX(VehicleFeatureCategory.SAFETY),
    TIRE_PRESSURE_MONITOR(VehicleFeatureCategory.SAFETY),
    // Motorcycles and ATVs (add-motos-cuadraciclos)
    COMBINED_BRAKES(VehicleFeatureCategory.SAFETY),
    FRONT_DISC_BRAKE(VehicleFeatureCategory.SAFETY),
    REAR_DISC_BRAKE(VehicleFeatureCategory.SAFETY),
    // Driver assistance
    REAR_CAMERA(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    CAMERA_360(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    REAR_PARKING_SENSORS(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    FRONT_PARKING_SENSORS(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    BLIND_SPOT_MONITOR(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    LANE_DEPARTURE_WARNING(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    LANE_KEEP_ASSIST(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    AUTOMATIC_EMERGENCY_BRAKING(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    REAR_CROSS_TRAFFIC_ALERT(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    PARK_ASSIST(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    ADAPTIVE_CRUISE_CONTROL(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    AUTO_HIGH_BEAMS(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    RAIN_SENSOR(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    AUTO_HEADLIGHTS(VehicleFeatureCategory.DRIVER_ASSISTANCE),
    // Exterior
    ALLOY_WHEELS(VehicleFeatureCategory.EXTERIOR),
    LED_LIGHTS(VehicleFeatureCategory.EXTERIOR),
    XENON_HEADLIGHTS(VehicleFeatureCategory.EXTERIOR),
    FOG_LIGHTS(VehicleFeatureCategory.EXTERIOR),
    TINTED_WINDOWS(VehicleFeatureCategory.EXTERIOR),
    ROOF_RAILS(VehicleFeatureCategory.EXTERIOR),
    SPOILER(VehicleFeatureCategory.EXTERIOR),
    SPARE_TIRE(VehicleFeatureCategory.EXTERIOR),
    // Mechanics (the drivetrain itself is the single-choice {@link Drivetrain} of the technical sheet)
    DIFFERENTIAL_LOCK(VehicleFeatureCategory.MECHANICAL),
    DRIVE_MODES(VehicleFeatureCategory.MECHANICAL),
    PADDLE_SHIFTERS(VehicleFeatureCategory.MECHANICAL),
    SPORT_SUSPENSION(VehicleFeatureCategory.MECHANICAL),
    TURBO(VehicleFeatureCategory.MECHANICAL),
    POWER_STEERING(VehicleFeatureCategory.MECHANICAL),
    // Motorcycles and ATVs (add-motos-cuadraciclos)
    ELECTRIC_START(VehicleFeatureCategory.MECHANICAL),
    KICK_START(VehicleFeatureCategory.MECHANICAL),
    FUEL_INJECTION(VehicleFeatureCategory.MECHANICAL),
    LIQUID_COOLING(VehicleFeatureCategory.MECHANICAL),
    QUICKSHIFTER(VehicleFeatureCategory.MECHANICAL),
    SLIPPER_CLUTCH(VehicleFeatureCategory.MECHANICAL),
    // Commercial (only when the commercial block applies; the refrigeration unit only with a REFRIGERATED body)
    REFRIGERATION_UNIT_WORKING(VehicleFeatureCategory.COMMERCIAL),
    HYDRAULIC_LIFTGATE(VehicleFeatureCategory.COMMERCIAL),
    TACHOGRAPH(VehicleFeatureCategory.COMMERCIAL),
    CARGO_TARP(VehicleFeatureCategory.COMMERCIAL),
    BRANDING_READY(VehicleFeatureCategory.COMMERCIAL),
    // Electric (only for ELECTRIC and PLUG_IN_HYBRID fuel)
    DC_FAST_CHARGING(VehicleFeatureCategory.ELECTRIC),
    HOME_CHARGER_INCLUDED(VehicleFeatureCategory.ELECTRIC),
    BATTERY_WARRANTY(VehicleFeatureCategory.ELECTRIC),
    // Extras and accessories installed on the vehicle, usually aftermarket (design D25). SIDE_STEPS, TOW_HITCH,
    // BEDLINER and BED_COVER moved here from EXTERIOR with the same codes; the cargo bed ones (BEDLINER, BED_COVER)
    // only apply when the commercial block applies (a pickup opens it).
    // Off-road
    SNORKEL(VehicleFeatureCategory.ACCESSORIES),
    WINCH(VehicleFeatureCategory.ACCESSORIES),
    LIFT_KIT(VehicleFeatureCategory.ACCESSORIES),
    ALL_TERRAIN_TIRES(VehicleFeatureCategory.ACCESSORIES),
    REINFORCED_BUMPER(VehicleFeatureCategory.ACCESSORIES),
    BULL_BAR(VehicleFeatureCategory.ACCESSORIES),
    SKID_PLATES(VehicleFeatureCategory.ACCESSORIES),
    SIDE_STEPS(VehicleFeatureCategory.ACCESSORIES),
    ROOF_RACK(VehicleFeatureCategory.ACCESSORIES),
    LED_LIGHT_BAR(VehicleFeatureCategory.ACCESSORIES),
    AUXILIARY_LIGHTS(VehicleFeatureCategory.ACCESSORIES),
    ONBOARD_AIR_COMPRESSOR(VehicleFeatureCategory.ACCESSORIES),
    AUXILIARY_FUEL_TANK(VehicleFeatureCategory.ACCESSORIES),
    SIDE_AWNING(VehicleFeatureCategory.ACCESSORIES),
    ROOFTOP_TENT(VehicleFeatureCategory.ACCESSORIES),
    ROLL_BAR(VehicleFeatureCategory.ACCESSORIES),
    FENDER_FLARES(VehicleFeatureCategory.ACCESSORIES),
    TOW_HITCH(VehicleFeatureCategory.ACCESSORIES),
    BIKE_RACK(VehicleFeatureCategory.ACCESSORIES),
    BEDLINER(VehicleFeatureCategory.ACCESSORIES),
    BED_COVER(VehicleFeatureCategory.ACCESSORIES),
    // Sound ("planta" is the Costa Rican name of the amplifier)
    AMPLIFIER(VehicleFeatureCategory.ACCESSORIES),
    SUBWOOFER(VehicleFeatureCategory.ACCESSORIES),
    SPEAKER_BOX(VehicleFeatureCategory.ACCESSORIES),
    UPGRADED_SPEAKERS(VehicleFeatureCategory.ACCESSORIES),
    SOUND_PROCESSOR(VehicleFeatureCategory.ACCESSORIES),
    // Style and performance
    PERFORMANCE_EXHAUST(VehicleFeatureCategory.ACCESSORIES),
    COLD_AIR_INTAKE(VehicleFeatureCategory.ACCESSORIES),
    ECU_TUNE(VehicleFeatureCategory.ACCESSORIES),
    BODY_KIT(VehicleFeatureCategory.ACCESSORIES),
    PAINT_PROTECTION_FILM(VehicleFeatureCategory.ACCESSORIES),
    CERAMIC_COATING(VehicleFeatureCategory.ACCESSORIES),
    SECURITY_FILM(VehicleFeatureCategory.ACCESSORIES),
    // Security and others
    DASHCAM(VehicleFeatureCategory.ACCESSORIES),
    GPS_TRACKER(VehicleFeatureCategory.ACCESSORIES),
    SEAT_COVERS(VehicleFeatureCategory.ACCESSORIES),
    RUBBER_FLOOR_MATS(VehicleFeatureCategory.ACCESSORIES),
    // Motorcycles and ATVs (add-motos-cuadraciclos)
    TOP_CASE(VehicleFeatureCategory.ACCESSORIES),
    SIDE_CASES(VehicleFeatureCategory.ACCESSORIES),
    ENGINE_GUARDS(VehicleFeatureCategory.ACCESSORIES),
    HAND_GUARDS(VehicleFeatureCategory.ACCESSORIES),
    PHONE_MOUNT(VehicleFeatureCategory.ACCESSORIES),
    CARGO_RACKS(VehicleFeatureCategory.ACCESSORIES),
    // History and documents (declared by the seller; "no accidents" is intentionally not offered, design D12).
    // WEIGHT_CARD_CURRENT (weights and dimensions card) only applies when the commercial block applies.
    SINGLE_OWNER(VehicleFeatureCategory.HISTORY),
    DEALER_MAINTENANCE(VehicleFeatureCategory.HISTORY),
    FACTORY_WARRANTY(VehicleFeatureCategory.HISTORY),
    TWO_KEYS(VehicleFeatureCategory.HISTORY),
    OWNER_MANUALS(VehicleFeatureCategory.HISTORY),
    PURCHASE_INVOICE(VehicleFeatureCategory.HISTORY),
    WEIGHT_CARD_CURRENT(VehicleFeatureCategory.HISTORY);

    private final VehicleFeatureCategory category;

    VehicleFeature(VehicleFeatureCategory category) {
        this.category = category;
    }

    public VehicleFeatureCategory getCategory() {
        return category;
    }
}
