package ai.motoria.listing.domain;

/**
 * Technical sheet declared by the seller (add-caracteristicas-vehiculo design D9). Every value is optional: null means
 * "not declared". Fuel and transmission are not repeated here: they are {@link Listing#getFuel()} (registry) and
 * {@link Listing#getTransmission()} (declared data step).
 */
public record TechnicalSpecs(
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
        Integer electricRangeKm) {

    public static final TechnicalSpecs EMPTY = new TechnicalSpecs(
            null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

    /**
     * The commercial block (cargo body, capacity, axles, cab and the COMMERCIAL toggles) applies when the use is
     * commercial or the body is a pickup, truck, van or microbus.
     */
    public boolean commercialApplies() {
        return (usage != null && usage.isCommercial()) || (bodyType != null && bodyType.opensCommercialBlock());
    }

    /**
     * The electric block (range and ELECTRIC toggles) applies to electric and plug-in hybrid vehicles. The fuel comes
     * from the registry; when it is unknown the block does not apply.
     */
    public static boolean electricApplies(Fuel fuel) {
        return fuel == Fuel.ELECTRIC || fuel == Fuel.PLUG_IN_HYBRID;
    }

    public boolean hasCommercialData() {
        return cargoBodyType != null || cargoCapacityKg != null || axles != null || cabType != null;
    }
}
