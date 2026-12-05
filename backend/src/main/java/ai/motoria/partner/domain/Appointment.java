package ai.motoria.partner.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Session reserved at a partner for an inspection (F2 design D7). Every transition is requested by the inspection
 * module through the scheduling port.
 * <p>
 * Not the buyer and seller appointment at a safe point of add-citas-y-compraventa (entity {@code Appointment} of the
 * module appointment, table appointment.appointment): the entity name is PartnerAppointment so both classes can be
 * mapped in the same persistence unit.
 */
@Entity(name = "PartnerAppointment")
@Table(name = "appointment", schema = "partner")
public class Appointment extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "partner_id", nullable = false)
    private UUID partnerId;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "service", nullable = false, length = 30)
    private PartnerOffering service;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private AppointmentStatus status;

    @Column(name = "checked_in_at")
    private Instant checkedInAt;

    @Column(name = "checked_in_by")
    private UUID checkedInBy;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "photos_total")
    private Integer photosTotal;

    @Column(name = "photos_rejected")
    private Integer photosRejected;

    @Column(name = "capture_alert")
    private Boolean captureAlert;

    @Column(name = "cancel_reason", length = 200)
    private String cancelReason;

    protected Appointment() {
    }

    public static Appointment book(UUID partnerId, UUID inspectionId, UUID sellerId, UUID vehicleId, Instant startsAt,
                                   Instant endsAt, PartnerOffering service) {
        Appointment appointment = new Appointment();
        appointment.id = UUID.randomUUID();
        appointment.partnerId = Objects.requireNonNull(partnerId);
        appointment.inspectionId = Objects.requireNonNull(inspectionId);
        appointment.sellerId = Objects.requireNonNull(sellerId);
        appointment.vehicleId = Objects.requireNonNull(vehicleId);
        appointment.startsAt = Objects.requireNonNull(startsAt);
        appointment.endsAt = Objects.requireNonNull(endsAt);
        appointment.service = Objects.requireNonNull(service);
        appointment.status = AppointmentStatus.BOOKED;
        return appointment;
    }

    public void cancel(String reason) {
        ensure(status.isActive(), "cancel");
        this.status = AppointmentStatus.CANCELLED;
        this.cancelReason = reason;
    }

    public void checkIn(UUID operatorId, Instant now) {
        ensure(status == AppointmentStatus.BOOKED, "check in");
        this.status = AppointmentStatus.CHECKED_IN;
        this.checkedInAt = now;
        this.checkedInBy = Objects.requireNonNull(operatorId);
    }

    public void markNoShow() {
        ensure(status == AppointmentStatus.BOOKED, "mark no-show");
        this.status = AppointmentStatus.NO_SHOW;
    }

    public void complete(Instant now) {
        ensure(status == AppointmentStatus.CHECKED_IN, "complete");
        this.status = AppointmentStatus.COMPLETED;
        this.completedAt = now;
    }

    public void recordCaptureOutcome(int photosTotal, int photosRejected, boolean captureAlert) {
        this.photosTotal = Math.max(0, photosTotal);
        this.photosRejected = Math.max(0, Math.min(photosRejected, photosTotal));
        this.captureAlert = captureAlert;
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " an appointment in state " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public PartnerOffering getService() {
        return service;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public Instant getCheckedInAt() {
        return checkedInAt;
    }

    public UUID getCheckedInBy() {
        return checkedInBy;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Integer getPhotosTotal() {
        return photosTotal;
    }

    public Integer getPhotosRejected() {
        return photosRejected;
    }

    public Boolean getCaptureAlert() {
        return captureAlert;
    }

    public String getCancelReason() {
        return cancelReason;
    }
}
