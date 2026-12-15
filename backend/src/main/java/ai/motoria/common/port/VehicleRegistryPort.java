package ai.motoria.common.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code vehicle}. Lets {@code listing} prefill the listing from the verified registry
 * data and check the seller's ownership without reading the vehicle schema.
 */
public interface VehicleRegistryPort {

    Optional<VehicleSnapshot> findVehicle(UUID vehicleId);

    OwnershipMatch checkOwnership(UUID vehicleId, String sellerIdNumberHash);

    /**
     * Records a difference between a registry attribute (VIN or COLOR) and the value observed in the photos of an
     * inspection (F2 design D6). The registry value is kept; repeated calls for the same inspection and key are
     * ignored.
     */
    void recordObservedDiscrepancy(UUID vehicleId, UUID inspectionId, String key, String registryValue,
                                   String observedValue);

    /**
     * Registers a plate (or finds the vehicle already registered) for the dealer import (add-captacion-mercado D6).
     * Same rules as {@code POST /vehicles}: invalid plates fail with the vehicle module's error code.
     *
     * @return the vehicle id
     */
    UUID registerPlate(String countryCode, String plate);
}
