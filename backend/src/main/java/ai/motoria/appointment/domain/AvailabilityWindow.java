package ai.motoria.appointment.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Objects;
import java.util.UUID;

/**
 * One weekly window in which the seller can bring the vehicle to a safe point (add-citas-y-compraventa, design D5).
 */
@Entity
@Table(name = "availability_window", schema = "appointment")
public class AvailabilityWindow extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 9)
    private DayOfWeek dayOfWeek;

    @Column(name = "starts_at", nullable = false)
    private LocalTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalTime endsAt;

    protected AvailabilityWindow() {
    }

    public static AvailabilityWindow of(UUID listingId, UUID sellerId, WeeklyWindow window) {
        AvailabilityWindow entity = new AvailabilityWindow();
        entity.id = UUID.randomUUID();
        entity.listingId = Objects.requireNonNull(listingId);
        entity.sellerId = Objects.requireNonNull(sellerId);
        entity.dayOfWeek = window.day();
        entity.startsAt = window.startsAt();
        entity.endsAt = window.endsAt();
        return entity;
    }

    public WeeklyWindow toWindow() {
        return new WeeklyWindow(dayOfWeek, startsAt, endsAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getSellerId() {
        return sellerId;
    }
}
