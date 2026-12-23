package ai.motoria.common.port;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Implemented by {@code catalog} (add-costo-de-uso): the reference fuel consumption of a vehicle, matched by levels
 * against {@code catalog.fuel_economy}. Nothing is estimated: empty means there is no row of that model.
 */
public interface FuelEconomyPort {

    Optional<Reference> find(Vehicle vehicle);

    /**
     * What is known of the vehicle. Enumerations travel with the codes of the listing (GASOLINE, AUTOMATIC, FOUR_WD...)
     * and may be null.
     *
     * @param catalogModelCode catalog model ({@code MAKE.MODEL}); null while the listing is not matched: the free
     *                         names are used then
     */
    record Vehicle(String brand, String model, String catalogModelCode, Integer modelYear, Integer displacementCc,
                   String fuel, String transmission, String drivetrain) {
    }

    /**
     * @param level            EXACT, NO_TRANSMISSION, NO_DISPLACEMENT or NEAREST_YEAR
     * @param approximate      anything but the very version: shown as «versión aproximada»
     * @param referenceYear    model year of the figures
     * @param variants         rows averaged
     * @param cityKml          km per liter in city; null for an electric vehicle
     * @param kwhPer100Km      electricity; null for a vehicle without plug
     * @param source           code of the source (EPA)
     * @param sourceRef        reference inside the source
     */
    record Reference(String level, boolean approximate, int referenceYear, int variants, BigDecimal cityKml,
                     BigDecimal highwayKml, BigDecimal combinedKml, BigDecimal kwhPer100Km, String source,
                     String sourceRef) {
    }
}
