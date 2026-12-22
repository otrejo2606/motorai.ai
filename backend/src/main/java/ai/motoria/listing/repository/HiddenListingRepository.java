package ai.motoria.listing.repository;

import ai.motoria.listing.domain.HiddenListing;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class HiddenListingRepository implements PanacheRepositoryBase<HiddenListing, HiddenListing.Key> {

    /** Hidden listings of a person, oldest first (the newest are the last ones, as in the browser list). */
    public List<UUID> listingIds(UUID userId, int max) {
        List<UUID> newestFirst = getEntityManager().createQuery("""
                        select h.id.listingId from HiddenListing h where h.id.userId = :user
                        order by h.createdAt desc, h.id.listingId""", UUID.class)
                .setParameter("user", userId)
                .setMaxResults(max)
                .getResultList();
        List<UUID> oldestFirst = new ArrayList<>(newestFirst);
        Collections.reverse(oldestFirst);
        return oldestFirst;
    }

    public long countFor(UUID userId) {
        return count("id.userId", userId);
    }

    /** Keeps only the {@code keep} most recent hidden listings of the person. */
    public int trim(UUID userId, int keep) {
        return getEntityManager().createNativeQuery("""
                        DELETE FROM listing.hidden_listing h WHERE h.user_id = :user AND h.listing_id NOT IN (
                            SELECT k.listing_id FROM listing.hidden_listing k WHERE k.user_id = :user
                            ORDER BY k.created_at DESC, k.listing_id LIMIT :keep)""")
                .setParameter("user", userId)
                .setParameter("keep", keep)
                .executeUpdate();
    }
}
