package ai.motoria.listing.domain;

/**
 * Groups of the closed equipment catalog (add-caracteristicas-vehiculo, design D1 and D25). The order is the order shown
 * in the portal; the frontend keeps the same list in {@code VEHICLE_FEATURE_CATEGORIES} of {@code @motoria/api}.
 * COMMERCIAL only applies when the commercial block applies and ELECTRIC only to electric and plug-in hybrid vehicles
 * ({@link ListingEquipmentPolicy}). ACCESSORIES groups the extras installed on the vehicle, usually aftermarket
 * (snorkel, winch, sound amplifier...); it goes before HISTORY so that the last tab stays the paperwork one.
 */
public enum VehicleFeatureCategory {
    COMFORT,
    TECHNOLOGY,
    SAFETY,
    DRIVER_ASSISTANCE,
    EXTERIOR,
    MECHANICAL,
    COMMERCIAL,
    ELECTRIC,
    ACCESSORIES,
    HISTORY
}
