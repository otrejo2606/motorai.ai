package ai.motoria.listing.domain;

/**
 * Body type declared by the seller (technical sheet, add-caracteristicas-vehiculo design D9). PICKUP, TRUCK, VAN and
 * MICROBUS open the commercial block.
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
    OTHER;

    public boolean opensCommercialBlock() {
        return this == PICKUP || this == TRUCK || this == VAN || this == MICROBUS;
    }
}
