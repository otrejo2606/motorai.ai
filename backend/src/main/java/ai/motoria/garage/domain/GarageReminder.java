package ai.motoria.garage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.common.port.WhatsAppNoticePort;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A reminder sent for a car: one per kind and due date (unique in V78), so the daily job never repeats it. When the owner
 * changes the date, the new date gets its own reminder.
 */
@Entity
@Table(name = "reminder", schema = "garage")
public class GarageReminder extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "car_id", nullable = false, updatable = false)
    private UUID carId;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 25, updatable = false)
    private ReminderKind kind;

    @Column(name = "due_on", nullable = false, updatable = false)
    private LocalDate dueOn;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "whatsapp", length = 12)
    private WhatsAppNoticePort.Outcome whatsapp;

    protected GarageReminder() {
    }

    public static GarageReminder sent(UUID carId, UUID ownerId, ReminderKind kind, LocalDate dueOn, Instant now) {
        GarageReminder reminder = new GarageReminder();
        reminder.id = UUID.randomUUID();
        reminder.carId = Objects.requireNonNull(carId);
        reminder.ownerId = Objects.requireNonNull(ownerId);
        reminder.kind = Objects.requireNonNull(kind);
        reminder.dueOn = Objects.requireNonNull(dueOn);
        reminder.sentAt = Objects.requireNonNull(now);
        return reminder;
    }

    public void whatsapp(WhatsAppNoticePort.Outcome outcome) {
        this.whatsapp = outcome;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCarId() {
        return carId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public ReminderKind getKind() {
        return kind;
    }

    public LocalDate getDueOn() {
        return dueOn;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public WhatsAppNoticePort.Outcome getWhatsapp() {
        return whatsapp;
    }
}
