package ai.motoria.listing.domain;

/**
 * Body type declared by the seller (technical sheet, add-caracteristicas-vehiculo design D9). PICKUP, TRUCK, VAN and
 * MICROBUS open the commercial block. Motorcycle and ATV bodies only fit those categories (add-motos-cuadraciclos).
 */
public enum BodyType {
    SEDAN,
    HATCHBACK,
    SUV,
    CROSSOVER,
    PICKUP,
    COUPE,
    CONVERTIBLE,
    WAGON,
    VAN,
    MINIVAN,
    MICROBUS,
    TRUCK,
    MOTORCYCLE,
    OTHER,
    // Motorcycles (add-motos-cuadraciclos); MOTORCYCLE above stays as "other motorcycle".
    SCOOTER,
    NAKED,
    SPORT_BIKE,
    TOURING,
    CRUISER,
    DUAL_SPORT,
    ENDURO,
    // ATVs: four-wheel quad and side-by-side.
    QUAD,
    UTV;

    public boolean opensCommercialBlock() {
        return this == PICKUP || this == TRUCK || this == VAN || this == MICROBUS;
    }

    /** Vehicle family the body belongs to; OTHER fits any family. */
    public ListingCategory family() {
        return switch (this) {
            case MOTORCYCLE, SCOOTER, NAKED, SPORT_BIKE, TOURING, CRUISER, DUAL_SPORT, ENDURO -> ListingCategory.MOTORCYCLE;
            case QUAD, UTV -> ListingCategory.ATV;
            case OTHER -> null;
            default -> ListingCategory.CAR;
        };
    }

    public boolean fits(ListingCategory category) {
        ListingCategory family = family();
        return family == null || family == ListingCategory.orCar(category).family();
    }
}
