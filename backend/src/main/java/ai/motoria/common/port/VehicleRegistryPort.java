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
     * Whether the user claimed the plate (registered it themselves, V107): only a claimant can start a listing on the
     * vehicle, so a vehicle id seen elsewhere does not give access to someone else's vehicle, and registering the plate
     * first never keeps its real owner or the next owner from publishing it.
     */
    boolean isClaimedBy(UUID vehicleId, UUID userId);

    /**
     * Whether the current registry data of the vehicle is the user's: produced by their own registry document or lookup,
     * or naming them as owner with a verified identity. The owner of a draft listing only sees (and gets prefilled)
     * registry data that is theirs.
     */
    boolean ownsRegistryData(UUID vehicleId, UUID userId);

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

    /**
     * Registry check of a listing whose publication was paid (add-publicacion-pagada). Reuses fresh registry data
     * (no new paid query); otherwise queries the registry once. Must be called outside a transaction.
     */
    RegistryCheckAnswer checkForListing(UUID vehicleId, UUID sellerId);

    /**
     * Registry check asked by an operator for a verification order (add-orden-verificacion): same reuse rules as
     * {@link #checkForListing}, logged with the ANALYST purpose. Must be called outside a transaction.
     */
    RegistryCheckAnswer checkForVerification(UUID vehicleId, UUID operatorId);

    enum RegistryCheckAnswer {
        /** The vehicle has verified registry data: apply it. */
        DATA,
        /** The registry answered but its data waits for the analyst: try again later, no attempt is counted. */
        WAITING,
        /** The registry could not answer now (unavailable or daily quota): try again later. */
        RETRY,
        /** The registry has nothing for this plate (not found or no agreement for the country). */
        NO_DATA
    }
}
