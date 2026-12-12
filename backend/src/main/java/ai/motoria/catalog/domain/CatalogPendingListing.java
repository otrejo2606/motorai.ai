package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * One listing that carries a pending name (V41 catalog.pending_listing): the usage count of the inbox. The listing id
 * has no FK because the listing lives in another schema.
 */
@Entity
@Table(name = "pending_listing", schema = "catalog")
public class CatalogPendingListing extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "pending_id", nullable = false)
    private UUID pendingId;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    protected CatalogPendingListing() {
    }

    public static CatalogPendingListing of(UUID pendingId, UUID listingId) {
        CatalogPendingListing usage = new CatalogPendingListing();
        usage.id = UUID.randomUUID();
        usage.pendingId = Objects.requireNonNull(pendingId);
        usage.listingId = Objects.requireNonNull(listingId);
        return usage;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPendingId() {
        return pendingId;
    }

    public UUID getListingId() {
        return listingId;
    }
}
