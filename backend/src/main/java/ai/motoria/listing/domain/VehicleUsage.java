package ai.motoria.listing.domain;

/**
 * Use of the vehicle declared by the seller (add-caracteristicas-vehiculo design D9). Every value but PRIVATE is
 * commercial and opens the commercial block.
 */
public enum VehicleUsage {
    PRIVATE,
    COMMERCIAL_LIGHT_CARGO,
    COMMERCIAL_HEAVY_CARGO,
    PASSENGER_TRANSPORT,
    RENTAL;

    public boolean isCommercial() {
        return this != PRIVATE;
    }
}
