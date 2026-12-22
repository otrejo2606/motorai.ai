package ai.motoria.inspection.service;

/**
 * The vehicle of an inspection as the OBD reading needs it (add-lectura-obd).
 *
 * @param makeCode    make code of the vehicle catalog (the listing's, or the make text normalized); null if unknown
 * @param expectedVin VIN of the registry, otherwise the one read in the inspection
 * @param expectedKm  odometer read in the inspection, otherwise the mileage of the listing
 */
public record ObdVehicle(
        String brand,
        String model,
        Integer modelYear,
        String makeCode,
        String plate,
        String expectedVin,
        Integer expectedKm) {
}
