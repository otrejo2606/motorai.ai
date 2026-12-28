package ai.motoria.listing.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.UUID;

/**
 * Reacts to vehicle.registry.completed: the active listings of that vehicle get the official data and a trust level
 * that depends on the ownership (add-publicacion-pagada), never REGISTRY_VERIFIED for a seller who is not the owner.
 */
@ApplicationScoped
public class ListingTrustService {

    @Inject
    ListingRegistryCheckService registryCheckService;

    public int markVehicleVerified(UUID vehicleId) {
        return registryCheckService.vehicleVerified(vehicleId);
    }
}
