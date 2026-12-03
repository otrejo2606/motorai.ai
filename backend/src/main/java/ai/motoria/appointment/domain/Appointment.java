package ai.motoria.appointment.domain;

import ai.motoria.appointment.exception.AppointmentErrorCodes;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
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
 * Visit to see a vehicle at a safe point of Motoria (add-citas-y-compraventa, design D3). Every transition is checked
 * here with {@link AppointmentStatus#canMoveTo}; an invalid one gives APPOINTMENT_INVALID_TRANSITION (HTTP 409).
 */
@Entity
@Table(name = "appointment", schema = "appointment")
public class Appointment extends AuditableEntity {

    static final int MAX_REASON_LENGTH = 500;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "vehicle_id", nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "safe_point_id", nullable = false)
    private UUID safePointId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private AppointmentStatus status;

    @Column(name = "proposed_starts_at")
    private Instant proposedStartsAt;

    @Column(name = "proposed_ends_at")
    private Instant proposedEndsAt;

    @Column(name = "cancellation_reason", length = MAX_REASON_LENGTH)
    private String cancellationReason;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "confirmed_by", length = 255)
    private String confirmedBy;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    @Column(name = "status_changed_by", nullable = false, length = 255)
    private String statusChangedBy;

    protected Appointment() {
    }

    /**
     * The buyer asks for a slot. The service has already checked that the slot is free and inside the availability.
     */
    public static Appointment request(UUID listingId, UUID vehicleId, UUID sellerId, UUID buyerId, UUID safePointId,
                                      TimeSlot slot, String actor, Instant now) {
        Objects.requireNonNull(buyerId);
        if (buyerId.equals(sellerId)) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_OWN_LISTING,
                    "The seller cannot book a visit to their own vehicle");
        }
        Appointment appointment = new Appointment();
        appointment.id = UUID.randomUUID();
        appointment.listingId = Objects.requireNonNull(listingId);
        appointment.vehicleId = Objects.requireNonNull(vehicleId);
        appointment.sellerId = Objects.requireNonNull(sellerId);
        appointment.buyerId = buyerId;
        appointment.safePointId = Objects.requireNonNull(safePointId);
        appointment.startsAt = slot.startsAt();
        appointment.endsAt = slot.endsAt();
        appointment.status = AppointmentStatus.REQUESTED;
        appointment.statusChangedAt = Objects.requireNonNull(now);
        appointment.statusChangedBy = Objects.requireNonNull(actor);
        return appointment;
    }

    /** Motoria confirms the requested slot. */
    public void confirm(String actor, Instant now) {
        if (status != AppointmentStatus.REQUESTED) {
            throw invalidTransition(AppointmentStatus.CONFIRMED);
        }
        moveTo(AppointmentStatus.CONFIRMED, actor, now);
        this.confirmedAt = now;
        this.confirmedBy = actor;
    }

    /** Motoria proposes another slot; the buyer accepts it or cancels. */
    public void proposeReschedule(TimeSlot slot, String actor, Instant now) {
        Objects.requireNonNull(slot);
        moveTo(AppointmentStatus.RESCHEDULE_PROPOSED, actor, now);
        this.proposedStartsAt = slot.startsAt();
        this.proposedEndsAt = slot.endsAt();
    }

    /** The buyer accepts the proposed slot: it becomes the slot of the visit, which is then confirmed. */
    public void acceptReschedule(String actor, Instant now) {
        if (status != AppointmentStatus.RESCHEDULE_PROPOSED) {
            throw invalidTransition(AppointmentStatus.CONFIRMED);
        }
        Instant newStart = proposedStartsAt;
        Instant newEnd = proposedEndsAt;
        moveTo(AppointmentStatus.CONFIRMED, actor, now);
        this.startsAt = newStart;
        this.endsAt = newEnd;
        this.confirmedAt = now;
        this.confirmedBy = actor;
    }

    /**
     * @param reason optional for the buyer and the seller, required for Motoria (APPOINTMENT_REASON_REQUIRED)
     */
    public void cancel(AppointmentActor by, String reason, String actor, Instant now) {
        Objects.requireNonNull(by);
        String cleaned = reason == null || reason.isBlank() ? null : reason.trim();
        if (by == AppointmentActor.MOTORIA && cleaned == null) {
            throw new InvalidRequestException(AppointmentErrorCodes.APPOINTMENT_REASON_REQUIRED,
                    "Motoria must give the reason when it cancels");
        }
        if (cleaned != null && cleaned.length() > MAX_REASON_LENGTH) {
            cleaned = cleaned.substring(0, MAX_REASON_LENGTH);
        }
        moveTo(by.cancelledStatus(), actor, now);
        this.cancellationReason = cleaned;
    }

    /** Motoria marks the visit as done, once it started. */
    public void complete(String actor, Instant now) {
        finish(AppointmentStatus.COMPLETED, actor, now);
    }

    /** Motoria marks that a party did not show up, once the visit started. */
    public void markNoShow(String actor, Instant now) {
        finish(AppointmentStatus.NO_SHOW, actor, now);
    }

    private void finish(AppointmentStatus target, String actor, Instant now) {
        if (!status.canMoveTo(target)) {
            throw invalidTransition(target);
        }
        if (now.isBefore(startsAt)) {
            throw new BusinessRuleException(AppointmentErrorCodes.APPOINTMENT_NOT_STARTED,
                    "The visit has not started yet");
        }
        moveTo(target, actor, now);
    }

    private void moveTo(AppointmentStatus target, String actor, Instant now) {
        if (!status.canMoveTo(target)) {
            throw invalidTransition(target);
        }
        this.status = target;
        this.statusChangedAt = Objects.requireNonNull(now);
        this.statusChangedBy = Objects.requireNonNull(actor);
        this.proposedStartsAt = null;
        this.proposedEndsAt = null;
    }

    private InvalidStateException invalidTransition(AppointmentStatus target) {
        return new InvalidStateException(AppointmentErrorCodes.APPOINTMENT_INVALID_TRANSITION,
                "An appointment in state " + status + " cannot move to " + target);
    }

    /** The slot of the visit and, while a reschedule is proposed, the proposed one: both are held. */
    public boolean occupies(TimeSlot slot) {
        if (!status.isActive()) {
            return false;
        }
        if (new TimeSlot(startsAt, endsAt).overlaps(slot)) {
            return true;
        }
        return proposedStartsAt != null && new TimeSlot(proposedStartsAt, proposedEndsAt).overlaps(slot);
    }

    public boolean isParty(UUID userId) {
        return userId != null && (userId.equals(buyerId) || userId.equals(sellerId));
    }

    public boolean sharesContact() {
        return status.sharesContact();
    }

    public TimeSlot slot() {
        return new TimeSlot(startsAt, endsAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getSafePointId() {
        return safePointId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public AppointmentStatus getStatus() {
        return status;
    }

    public Instant getProposedStartsAt() {
        return proposedStartsAt;
    }

    public Instant getProposedEndsAt() {
        return proposedEndsAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }

    public String getStatusChangedBy() {
        return statusChangedBy;
    }
}
