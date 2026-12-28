package ai.motoria.vehicle.service;

import ai.motoria.vehicle.dto.RegisterVehicleRequest;
import ai.motoria.common.port.OwnershipMatch;
import ai.motoria.common.port.VehicleRegistryPort;
import ai.motoria.common.port.VehicleSnapshot;
import ai.motoria.vehicle.domain.OwnershipPolicy;
import ai.motoria.vehicle.domain.RegistryDiscrepancy;
import ai.motoria.vehicle.domain.VehicleAttributeKey;
import ai.motoria.vehicle.mapper.VehicleMapper;
import ai.motoria.vehicle.repository.RegistryDiscrepancyRepository;
import ai.motoria.vehicle.repository.VehicleClaimRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of the shared {@link VehicleRegistryPort} owned by the vehicle module.
 */
@ApplicationScoped
public class VehicleRegistryPortAdapter implements VehicleRegistryPort {

    private static final int MAX_VALUE = 500;

    @Inject
    VehicleRepository vehicleRepository;

    @Inject
    VehicleService vehicleService;

    @Inject
    VehicleMapper vehicleMapper;

    @Inject
    RegistryDiscrepancyRepository registryDiscrepancyRepository;

    @Inject
    VehicleRegistryLookupService registryLookupService;

    @Inject
    VehicleClaimRepository vehicleClaimRepository;

    @Override
    @Transactional
    public Optional<VehicleSnapshot> findVehicle(UUID vehicleId) {
        return vehicleRepository.findByIdOptional(vehicleId).map(vehicleMapper::toSnapshot);
    }

    @Override
    @Transactional
    public boolean isClaimedBy(UUID vehicleId, UUID userId) {
        return vehicleClaimRepository.hasClaim(vehicleId, userId);
    }

    @Override
    @Transactional
    public boolean ownsRegistryData(UUID vehicleId, UUID userId) {
        return userId != null && vehicleRepository.findByIdOptional(vehicleId)
                .map(vehicle -> vehicleService.ownsRegistryData(vehicle, userId)).orElse(false);
    }

    @Override
    @Transactional
    public OwnershipMatch checkOwnership(UUID vehicleId, String sellerIdNumberHash) {
        return vehicleRepository.findByIdOptional(vehicleId)
                .map(vehicle -> OwnershipPolicy.compare(
                        vehicle.attributeValue(VehicleAttributeKey.OWNER_ID_HASH).orElse(null), sellerIdNumberHash))
                .orElse(OwnershipMatch.UNKNOWN);
    }

    /**
     * Only VIN and COLOR are compared with the photos (F2 design D6); other keys are ignored. Idempotent per
     * inspection and key, so a reanalysis does not duplicate the row.
     */
    @Override
    @Transactional
    public void recordObservedDiscrepancy(UUID vehicleId, UUID inspectionId, String key, String registryValue,
                                          String observedValue) {
        VehicleAttributeKey attributeKey;
        try {
            attributeKey = VehicleAttributeKey.valueOf(key);
        } catch (IllegalArgumentException | NullPointerException exception) {
            return;
        }
        if (attributeKey != VehicleAttributeKey.VIN && attributeKey != VehicleAttributeKey.COLOR) {
            return;
        }
        if (vehicleRepository.findByIdOptional(vehicleId).isEmpty()
                || registryDiscrepancyRepository.existsForInspection(inspectionId, attributeKey)) {
            return;
        }
        registryDiscrepancyRepository.persist(RegistryDiscrepancy.observed(vehicleId, inspectionId, attributeKey,
                truncate(registryValue), truncate(observedValue)));
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= MAX_VALUE ? value : value.substring(0, MAX_VALUE);
    }

    @Override
    public RegistryCheckAnswer checkForListing(UUID vehicleId, UUID sellerId) {
        return registryLookupService.checkForPaidListing(vehicleId, sellerId);
    }

    @Override
    public RegistryCheckAnswer checkForVerification(UUID vehicleId, UUID operatorId) {
        return registryLookupService.checkForAnalyst(vehicleId, operatorId);
    }

    @Override
    public UUID registerPlate(String countryCode, String plate) {
        return vehicleService.register(new RegisterVehicleRequest(countryCode, plate)).id();
    }
}
