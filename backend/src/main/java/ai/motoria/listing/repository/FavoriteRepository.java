package ai.motoria.listing.repository;

import ai.motoria.listing.domain.Favorite;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class FavoriteRepository implements PanacheRepositoryBase<Favorite, Favorite.Key> {

    public List<UUID> listingIds(UUID userId) {
        return getEntityManager().createQuery(
                        "select f.id.listingId from Favorite f where f.id.userId = :user order by f.createdAt desc", UUID.class)
                .setParameter("user", userId)
                .setMaxResults(500)
                .getResultList();
    }

    public List<UUID> usersOf(UUID listingId) {
        return getEntityManager().createQuery(
                        "select f.id.userId from Favorite f where f.id.listingId = :listing", UUID.class)
                .setParameter("listing", listingId)
                .setMaxResults(5000)
                .getResultList();
    }

    public long countFor(UUID listingId) {
        return count("id.listingId", listingId);
    }

    /** Published favorites of a person, newest first (ids only; the page is read by id). */
    @SuppressWarnings("unchecked")
    public List<UUID> publishedListingIds(UUID userId, int page, int size) {
        return getEntityManager().createNativeQuery("""
                        SELECT f.listing_id FROM listing.favorite f JOIN listing.listing l ON l.id = f.listing_id
                        WHERE f.user_id = :user AND l.status = 'PUBLISHED'
                        ORDER BY f.created_at DESC LIMIT :size OFFSET :offset""", UUID.class)
                .setParameter("user", userId)
                .setParameter("size", size)
                .setParameter("offset", page * size)
                .getResultList();
    }

    public long countPublished(UUID userId) {
        return ((Number) getEntityManager().createNativeQuery("""
                        SELECT count(*) FROM listing.favorite f JOIN listing.listing l ON l.id = f.listing_id
                        WHERE f.user_id = :user AND l.status = 'PUBLISHED'""")
                .setParameter("user", userId)
                .getSingleResult()).longValue();
    }
}
