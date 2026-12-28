package ai.motoria.listing.domain;

/**
 * Mark of a dealer listing (add-atajos-agencia-premium): new (0 km) or used. Only a dealer may mark a listing as new,
 * and a new vehicle has at most {@link #NEW_MAX_MILEAGE_KM} km.
 */
public enum VehicleStock {
    NEW,
    USED;

    /** Delivery and test-drive kilometres a new vehicle may carry. */
    public static final int NEW_MAX_MILEAGE_KM = 1000;
}
