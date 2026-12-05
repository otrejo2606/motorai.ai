package ai.motoria.certification.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Certificate issued when an inspection closes with a level (F2 design D8). Valid for the configured period; a newer
 * certificate of the same listing supersedes it; the backoffice can revoke it with a reason.
 */
@Entity
@Table(name = "certification", schema = "certification")
public class Certification extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 30)
    private CertificationLevel level;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CertificationStatus status;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "valid_until", nullable = false)
    private Instant validUntil;

    @Column(name = "revoked_by", length = 255)
    private String revokedBy;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoke_reason", length = 500)
    private String revokeReason;

    protected Certification() {
    }

    public static Certification issue(UUID inspectionId, UUID listingId, UUID vehicleId, CertificationLevel level,
                                      Instant now, Duration validity) {
        Certification certification = new Certification();
        certification.id = UUID.randomUUID();
        certification.inspectionId = Objects.requireNonNull(inspectionId);
        certification.listingId = Objects.requireNonNull(listingId);
        certification.vehicleId = Objects.requireNonNull(vehicleId);
        certification.level = Objects.requireNonNull(level);
        certification.status = CertificationStatus.ACTIVE;
        certification.issuedAt = now;
        certification.validUntil = now.plus(validity);
        return certification;
    }

    public void supersede() {
        ensureActive();
        this.status = CertificationStatus.SUPERSEDED;
    }

    public void revoke(String reason, String revokedBy, Instant now) {
        ensureActive();
        this.status = CertificationStatus.REVOKED;
        this.revokeReason = reason;
        this.revokedBy = revokedBy;
        this.revokedAt = now;
    }

    public void expire() {
        ensureActive();
        this.status = CertificationStatus.EXPIRED;
    }

    public boolean isActiveAt(Instant now) {
        return status == CertificationStatus.ACTIVE && validUntil.isAfter(now);
    }

    private void ensureActive() {
        if (status != CertificationStatus.ACTIVE) {
            throw new IllegalStateException("Certification must be ACTIVE but was " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public CertificationLevel getLevel() {
        return level;
    }

    public CertificationStatus getStatus() {
        return status;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public String getRevokedBy() {
        return revokedBy;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public String getRevokeReason() {
        return revokeReason;
    }
}
