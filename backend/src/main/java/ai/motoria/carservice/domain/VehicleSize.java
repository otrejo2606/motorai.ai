package ai.motoria.carservice.domain;

import java.util.Locale;

/**
 * Size of a vehicle for the price of a service (design D2). Derived from the body type of the listing, of the model
 * data or chosen by the customer:
 * <pre>
 * BodyType                                  Size
 * HATCHBACK, COUPE, CONVERTIBLE             COMPACT
 * SEDAN, WAGON                              SEDAN
 * CROSSOVER, SUV (fewer than 7 seats)       SUV
 * SUV with 7 seats or more, PICKUP, TRUCK   LARGE (SUV grande / pickup)
 * VAN, MINIVAN, MICROBUS, CAMPER_VAN        VAN
 * motorcycles, ATVs, MOTORHOME, CARAVAN, OTHER: no size (the customer chooses one)
 * </pre>
 */
public enum VehicleSize {
    COMPACT,
    SEDAN,
    SUV,
    LARGE,
    VAN;

    /**
     * @param bodyType name of {@code BodyType} (case-insensitive) or null
     * @param seats    seats when known (a listing), else null
     * @return the size, or null when the body is unknown or not a car
     */
    public static VehicleSize fromBody(String bodyType, Integer seats) {
        if (bodyType == null || bodyType.isBlank()) {
            return null;
        }
        return switch (bodyType.strip().toUpperCase(Locale.ROOT)) {
            case "HATCHBACK", "COUPE", "CONVERTIBLE" -> COMPACT;
            case "SEDAN", "WAGON" -> SEDAN;
            case "CROSSOVER" -> SUV;
            case "SUV" -> seats != null && seats >= 7 ? LARGE : SUV;
            case "PICKUP", "TRUCK" -> LARGE;
            case "VAN", "MINIVAN", "MICROBUS", "CAMPER_VAN" -> VAN;
            default -> null;
        };
    }

    public static VehicleSize parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
