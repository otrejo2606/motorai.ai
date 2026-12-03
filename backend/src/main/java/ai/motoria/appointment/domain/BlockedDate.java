package ai.motoria.appointment.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A date the seller cannot attend, an exception to the weekly availability (table availability_exception of V14).
 */
@Entity
@Table(name = "availability_exception", schema = "appointment")
public class BlockedDate extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "blocked_on", nullable = false)
    private LocalDate blockedOn;

    protected BlockedDate() {
    }

    public static BlockedDate of(UUID listingId, UUID sellerId, LocalDate date) {
        BlockedDate entity = new BlockedDate();
        entity.id = UUID.randomUUID();
        entity.listingId = Objects.requireNonNull(listingId);
        entity.sellerId = Objects.requireNonNull(sellerId);
        entity.blockedOn = Objects.requireNonNull(date);
        return entity;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public LocalDate getBlockedOn() {
        return blockedOn;
    }
}
