package ai.motoria.coverage.domain;

import java.time.Instant;

/**
 * Frozen copy of the vehicle when the request was made (design D2): plate, partial VIN, brand, model, year, mileage and
 * date. Never data of the registered owner.
 */
public record VehicleInfo(String plate, String vinPartial, String brand, String model, Integer year, Integer mileage,
                          Instant capturedAt) {

    /** Last characters of a VIN only (design D8: minimum data). */
    public static String partialVin(String vin) {
        if (vin == null || vin.isBlank()) {
            return null;
        }
        String clean = vin.strip().toUpperCase();
        return clean.length() <= 6 ? clean : clean.substring(clean.length() - 6);
    }

    public String label() {
        StringBuilder label = new StringBuilder();
        if (brand != null) {
            label.append(brand);
        }
        if (model != null) {
            label.append(label.isEmpty() ? "" : " ").append(model);
        }
        if (year != null) {
            label.append(label.isEmpty() ? "" : " ").append(year);
        }
        if (label.isEmpty() && plate != null) {
            label.append(plate);
        }
        return label.toString();
    }
}
