package ai.motoria.common.port;

import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code garage} (add-marketplace-accesorios): the cars of «Mi Garaje» of a person with their catalog
 * make and model and the tire size they keep, so the marketplace can filter «Compatible con su carro» and offer the
 * tire size without reading the garage tables.
 */
public interface GarageVehiclesPort {

    List<GarageVehicle> carsOf(UUID ownerId);

    /**
     * @param makeCode  make code of the vehicle catalog (MITSUBISHI) or null
     * @param modelCode model code of the vehicle catalog (MITSUBISHI.OUTLANDER) or null
     * @param plateKey plate without spaces or dashes (to look up a TIVE card of the same plate)
     * @param tireSize canonical size (225/55R18) or null when the owner did not write it
     */
    record GarageVehicle(UUID id, String title, String makeCode, String modelCode, String brand, String model,
                         Integer modelYear, String plateKey, String tireSize) {
    }
}
