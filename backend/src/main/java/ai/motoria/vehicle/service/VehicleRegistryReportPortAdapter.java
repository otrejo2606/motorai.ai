package ai.motoria.vehicle.service;

import ai.motoria.common.port.VehicleRegistryReportPort;
import ai.motoria.vehicle.domain.Vehicle;
import ai.motoria.vehicle.repository.RegistryExtraRepository;
import ai.motoria.vehicle.repository.VehicleRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementation of {@link VehicleRegistryReportPort} (add-informe-vehiculo). Owner data never leaves the module; the
 * report decides what each reader sees of the rest.
 */
@ApplicationScoped
public class VehicleRegistryReportPortAdapter implements VehicleRegistryReportPort {

    @Inject
    VehicleRepository vehicleRepository;

    @Inject
    RegistryExtraRepository registryExtraRepository;

    @Override
    @Transactional
    public Optional<RegistryReport> find(UUID vehicleId) {
        if (vehicleId == null) {
            return Optional.empty();
        }
        return vehicleRepository.findByIdOptional(vehicleId).map(this::report);
    }

    @Override
    @Transactional
    public Optional<UUID> findVehicleId(String countryCode, String plateKey) {
        if (countryCode == null || plateKey == null || plateKey.isBlank()) {
            return Optional.empty();
        }
        return vehicleRepository.findByCountryAndPlate(countryCode, plateKey).map(Vehicle::getId);
    }

    private RegistryReport report(Vehicle vehicle) {
        List<Attribute> attributes = vehicle.getAttributes().stream()
                .filter(attribute -> !attribute.getKey().isOwnerData())
                .map(attribute -> new Attribute(attribute.getKey().name(), attribute.getValue(),
                        attribute.getKey().isPublic()))
                .toList();
        List<Encumbrance> encumbrances = vehicle.getEncumbrances().stream()
                .map(encumbrance -> new Encumbrance(encumbrance.getType().name(), encumbrance.getDescription(),
                        encumbrance.isBlocksTransfer()))
                .toList();
        List<Extra> extras = registryExtraRepository.listByVehicle(vehicle.getId()).stream()
                .map(extra -> new Extra(extra.key().name(), extra.value(), extra.source(), extra.observedAt()))
                .toList();
        return new RegistryReport(vehicle.getId(), vehicle.getCountryCode(), vehicle.getPlate(),
                vehicle.getStatus().name(),
                vehicle.getRegistrySource() == null ? null : vehicle.getRegistrySource().name(),
                vehicle.getRegistryCheckedAt(), vehicle.isTransferBlocked(), attributes, encumbrances, extras);
    }
}
