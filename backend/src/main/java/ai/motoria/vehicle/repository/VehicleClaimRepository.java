package ai.motoria.vehicle.repository;

import ai.motoria.vehicle.domain.VehicleClaim;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.time.Instant;
import java.util.UUID;

@ApplicationScoped
public class VehicleClaimRepository implements PanacheRepositoryBase<VehicleClaim, VehicleClaim.Key> {

    /**
     * Records the claim once (primary key (vehicle_id, user_id)); a repeated registration of the plate is a no-op and
     * never fails the caller's transaction.
     */
    public void claim(UUID vehicleId, UUID userId, Instant now) {
        getEntityManager().createNativeQuery("INSERT INTO vehicle.vehicle_claim (vehicle_id, user_id, created_at) "
                        + "VALUES (?1, ?2, ?3) ON CONFLICT DO NOTHING")
                .setParameter(1, vehicleId)
                .setParameter(2, userId)
                .setParameter(3, now)
                .executeUpdate();
    }

    public boolean hasClaim(UUID vehicleId, UUID userId) {
        if (vehicleId == null || userId == null) {
            return false;
        }
        return count("id.vehicleId = ?1 and id.userId = ?2", vehicleId, userId) > 0;
    }
}
