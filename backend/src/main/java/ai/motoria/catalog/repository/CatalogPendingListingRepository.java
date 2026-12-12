package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogPendingListing;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence only, fixed JPQL with parameters ({@code ux_catalog_pending_listing} and
 * {@code ix_catalog_pending_listing_listing} of V41).
 */
@ApplicationScoped
public class CatalogPendingListingRepository implements PanacheRepositoryBase<CatalogPendingListing, UUID> {

    public boolean exists(UUID pendingId, UUID listingId) {
        return count("pendingId = ?1 and listingId = ?2", pendingId, listingId) > 0;
    }

    /** Number of listings of each pending name of the page. */
    public Map<UUID, Long> countByPending(Collection<UUID> pendingIds) {
        Map<UUID, Long> counts = new HashMap<>();
        if (pendingIds.isEmpty()) {
            return counts;
        }
        List<Object[]> rows = getEntityManager()
                .createQuery("select p.pendingId, count(p) from CatalogPendingListing p where p.pendingId in :ids"
                        + " group by p.pendingId", Object[].class)
                .setParameter("ids", pendingIds)
                .getResultList();
        for (Object[] row : rows) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    /**
     * Open pending names written by the seller that a listing carries (limit of design D5 against flooding the inbox
     * of the ADMIN with free text from one listing).
     */
    public long countOpenSellerNames(UUID listingId) {
        return getEntityManager()
                .createQuery("select count(u) from CatalogPendingListing u, CatalogPending p where u.pendingId = p.id"
                        + " and u.listingId = :listing and p.origin = :origin and p.status = :status", Long.class)
                .setParameter("listing", listingId)
                .setParameter("origin", ai.motoria.catalog.domain.CatalogEnums.PendingOrigin.SELLER)
                .setParameter("status", ai.motoria.catalog.domain.CatalogEnums.PendingStatus.PENDING)
                .getSingleResult();
    }

    public List<UUID> listingsOf(UUID pendingId) {
        return getEntityManager()
                .createQuery("select p.listingId from CatalogPendingListing p where p.pendingId = :id"
                        + " order by p.listingId", UUID.class)
                .setParameter("id", pendingId)
                .getResultList();
    }
}
