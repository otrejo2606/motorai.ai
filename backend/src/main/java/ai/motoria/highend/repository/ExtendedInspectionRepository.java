package ai.motoria.highend.repository;

import ai.motoria.highend.domain.ExtendedInspection;
import io.quarkus.panache.common.Sort;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ExtendedInspectionRepository implements PanacheRepositoryBase<ExtendedInspection, UUID> {

    public Optional<ExtendedInspection> latest(UUID listingId) {
        return find("listingId", Sort.descending("inspectedOn").and("createdAt", Sort.Direction.Descending), listingId)
                .firstResultOptional();
    }

    /** Inspections of the listings, newest first (the caller keeps the first of each listing). */
    public List<ExtendedInspection> byListings(Collection<UUID> listingIds) {
        if (listingIds.isEmpty()) {
            return List.of();
        }
        return list("listingId in ?1", Sort.descending("inspectedOn").and("createdAt", Sort.Direction.Descending),
                listingIds);
    }
}
