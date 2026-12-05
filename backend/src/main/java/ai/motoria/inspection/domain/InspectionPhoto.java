package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Photo of a protocol slot used by an inspection: copied from the listing (REMOTE) or captured by the partner
 * operator with the device location (PARTNER), F2 design D5.
 */
@Entity
@Table(name = "inspection_photo", schema = "inspection")
public class InspectionPhoto extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "slot", nullable = false, length = 30)
    private String slot;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private PhotoSource source;

    @Column(name = "captured_by")
    private UUID capturedBy;

    @Column(name = "capture_latitude", precision = 9, scale = 6)
    private BigDecimal captureLatitude;

    @Column(name = "capture_longitude", precision = 9, scale = 6)
    private BigDecimal captureLongitude;

    @Column(name = "capture_accuracy_m")
    private Integer captureAccuracyMeters;

    @Column(name = "captured_at")
    private Instant capturedAt;

    @Column(name = "distance_m")
    private Integer distanceMeters;

    @Column(name = "outside_geofence", nullable = false)
    private boolean outsideGeofence;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PhotoStatus status;

    @Column(name = "rejection_reason", length = 40)
    private String rejectionReason;

    @Column(name = "similar_media_id")
    private UUID similarMediaId;

    @Column(name = "similarity_distance")
    private Integer similarityDistance;

    protected InspectionPhoto() {
    }

    public static InspectionPhoto fromListing(UUID inspectionId, UUID vehicleId, String slot, UUID mediaId) {
        InspectionPhoto photo = base(inspectionId, vehicleId, slot, mediaId);
        photo.source = PhotoSource.SELLER_UPLOAD;
        return photo;
    }

    public static InspectionPhoto captured(UUID inspectionId, UUID vehicleId, String slot, UUID mediaId, UUID operatorId,
                                           Double latitude, Double longitude, Integer accuracyMeters, Instant capturedAt,
                                           CaptureLocationPolicy.Result location) {
        InspectionPhoto photo = base(inspectionId, vehicleId, slot, mediaId);
        photo.source = PhotoSource.PARTNER_CAPTURE;
        photo.capturedBy = Objects.requireNonNull(operatorId);
        photo.captureLatitude = latitude == null ? null : BigDecimal.valueOf(latitude).setScale(6, RoundingMode.HALF_UP);
        photo.captureLongitude = longitude == null ? null : BigDecimal.valueOf(longitude).setScale(6, RoundingMode.HALF_UP);
        photo.captureAccuracyMeters = accuracyMeters;
        photo.capturedAt = capturedAt;
        photo.distanceMeters = location.distanceMeters();
        photo.outsideGeofence = location.outside();
        return photo;
    }

    private static InspectionPhoto base(UUID inspectionId, UUID vehicleId, String slot, UUID mediaId) {
        InspectionPhoto photo = new InspectionPhoto();
        photo.id = UUID.randomUUID();
        photo.inspectionId = Objects.requireNonNull(inspectionId);
        photo.vehicleId = Objects.requireNonNull(vehicleId);
        photo.slot = Objects.requireNonNull(slot);
        photo.mediaId = Objects.requireNonNull(mediaId);
        photo.status = PhotoStatus.ACCEPTED;
        photo.outsideGeofence = false;
        return photo;
    }

    /**
     * Replaces the capture of the same slot (the operator retakes the photo).
     */
    public void replaceCapture(UUID mediaId, UUID operatorId, Double latitude, Double longitude, Integer accuracyMeters,
                               Instant capturedAt, CaptureLocationPolicy.Result location) {
        this.mediaId = Objects.requireNonNull(mediaId);
        this.capturedBy = Objects.requireNonNull(operatorId);
        this.captureLatitude = latitude == null ? null : BigDecimal.valueOf(latitude).setScale(6, RoundingMode.HALF_UP);
        this.captureLongitude = longitude == null ? null : BigDecimal.valueOf(longitude).setScale(6, RoundingMode.HALF_UP);
        this.captureAccuracyMeters = accuracyMeters;
        this.capturedAt = capturedAt;
        this.distanceMeters = location.distanceMeters();
        this.outsideGeofence = location.outside();
        this.status = PhotoStatus.ACCEPTED;
        this.rejectionReason = null;
        this.similarMediaId = null;
        this.similarityDistance = null;
    }

    public void reject(String reason, UUID similarMediaId, Integer distance) {
        this.status = PhotoStatus.REJECTED;
        this.rejectionReason = reason;
        this.similarMediaId = similarMediaId;
        this.similarityDistance = distance;
    }

    /**
     * The analyst dismissed the alert that rejected the photo (false positive).
     */
    public void accept() {
        this.status = PhotoStatus.ACCEPTED;
        this.rejectionReason = null;
    }

    public boolean isAccepted() {
        return status == PhotoStatus.ACCEPTED;
    }

    public boolean hasLocation() {
        return captureLatitude != null && captureLongitude != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public String getSlot() {
        return slot;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public PhotoSource getSource() {
        return source;
    }

    public UUID getCapturedBy() {
        return capturedBy;
    }

    public BigDecimal getCaptureLatitude() {
        return captureLatitude;
    }

    public BigDecimal getCaptureLongitude() {
        return captureLongitude;
    }

    public Integer getCaptureAccuracyMeters() {
        return captureAccuracyMeters;
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public Integer getDistanceMeters() {
        return distanceMeters;
    }

    public boolean isOutsideGeofence() {
        return outsideGeofence;
    }

    public PhotoStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public UUID getSimilarMediaId() {
        return similarMediaId;
    }

    public Integer getSimilarityDistance() {
        return similarityDistance;
    }
}
