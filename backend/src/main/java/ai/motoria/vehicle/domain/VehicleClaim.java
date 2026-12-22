package ai.motoria.vehicle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A user registered this plate (V107). The vehicle is shared by country and plate; each claimant may run their own
 * registry lookup, attach their own registry document and start their own listing, but a claim alone does not show the
 * registry data of someone else (see VehicleService#canSeeRegistryData).
 */
@Entity
@Table(name = "vehicle_claim", schema = "vehicle")
public class VehicleClaim {

    @EmbeddedId
    private Key id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected VehicleClaim() {
    }

    public Key getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "vehicle_id", nullable = false)
        private UUID vehicleId;

        @Column(name = "user_id", nullable = false)
        private UUID userId;

        protected Key() {
        }

        public Key(UUID vehicleId, UUID userId) {
            this.vehicleId = vehicleId;
            this.userId = userId;
        }

        public UUID getVehicleId() {
            return vehicleId;
        }

        public UUID getUserId() {
            return userId;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(vehicleId, key.vehicleId)
                    && Objects.equals(userId, key.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(vehicleId, userId);
        }
    }
}
