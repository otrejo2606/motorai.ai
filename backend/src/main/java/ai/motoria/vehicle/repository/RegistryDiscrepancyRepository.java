package ai.motoria.vehicle.repository;

import ai.motoria.vehicle.domain.RegistryDiscrepancy;
import ai.motoria.vehicle.domain.VehicleAttributeKey;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class RegistryDiscrepancyRepository implements PanacheRepositoryBase<RegistryDiscrepancy, UUID> {

    public List<RegistryDiscrepancy> listByVehicle(UUID vehicleId) {
        return list("vehicleId", vehicleId);
    }

    public boolean existsForInspection(UUID inspectionId, VehicleAttributeKey key) {
        return count("from RegistryDiscrepancy d where d.inspectionId = ?1 and d.key = ?2", inspectionId, key) > 0;
    }
}
