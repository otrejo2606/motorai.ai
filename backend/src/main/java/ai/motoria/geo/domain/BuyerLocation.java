package ai.motoria.geo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * The place a signed-in buyer chose for «Cerca de» (add-ubicacion-cercania): only the canton and, optionally, the
 * district. Never coordinates, never an address; the person can delete it at any time.
 */
@Entity
@Table(name = "buyer_location", schema = "geo")
public class BuyerLocation {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "canton_code", nullable = false, length = 3)
    private String cantonCode;

    @Column(name = "district_code", length = 5)
    private String districtCode;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected BuyerLocation() {
    }

    public static BuyerLocation of(UUID userId, String cantonCode, String districtCode, Instant now) {
        BuyerLocation location = new BuyerLocation();
        location.userId = Objects.requireNonNull(userId);
        location.change(cantonCode, districtCode, now);
        return location;
    }

    public void change(String cantonCode, String districtCode, Instant now) {
        this.cantonCode = Objects.requireNonNull(cantonCode);
        this.districtCode = districtCode;
        this.updatedAt = Objects.requireNonNull(now);
    }

    public UUID getUserId() {
        return userId;
    }

    public String getCantonCode() {
        return cantonCode;
    }

    public String getDistrictCode() {
        return districtCode;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
