package ai.motoria.listing.repository;

import ai.motoria.listing.domain.SavedSearch;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class SavedSearchRepository implements PanacheRepositoryBase<SavedSearch, UUID> {

    public List<SavedSearch> forUser(UUID userId) {
        return list("userId", Sort.descending("createdAt"), userId);
    }

    public long countForUser(UUID userId) {
        return count("userId", userId);
    }

    /** Active searches checked longest ago first. */
    public List<UUID> dueIds(int limit) {
        return getEntityManager()
                .createQuery("select s.id from SavedSearch s where s.active = true order by s.lastCheckedAt", UUID.class)
                .setMaxResults(limit)
                .getResultList();
    }
}
