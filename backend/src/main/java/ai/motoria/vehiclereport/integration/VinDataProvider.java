package ai.motoria.vehiclereport.integration;

/**
 * Decoding of a VIN and the factory recalls of its make, model and year (add-informe-vehiculo, design D4).
 * Interchangeable by configuration (motoria.vehicle-report.vin.provider = nhtsa | demo). The caller only passes VINs
 * that {@code VinValidator} accepted (17 characters, letters and digits, correct check digit).
 */
public interface VinDataProvider {

    /** NHTSA or DEMO: stored with the answer and shown as its source. */
    String name();

    /** Never throws: an answer that could not be obtained is {@link VinData#failed()}. */
    VinData lookup(String vin);
}
