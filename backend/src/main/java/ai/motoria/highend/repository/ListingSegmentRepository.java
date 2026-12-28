package ai.motoria.highend.repository;

import ai.motoria.highend.domain.CollectionStatus;
import ai.motoria.highend.domain.ListingSegment;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ListingSegmentRepository implements PanacheRepositoryBase<ListingSegment, UUID> {

    public Optional<ListingSegment> findForUpdate(UUID listingId) {
        return findByIdOptional(listingId, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<ListingSegment> findByIds(Collection<UUID> listingIds) {
        return listingIds.isEmpty() ? List.of() : list("listingId in ?1", listingIds);
    }

    /** Backoffice: high-end listings, the overridden ones and the collection marks, newest change first. */
    public PanacheQuery<ListingSegment> search(Boolean highEnd, CollectionStatus collectionStatus, boolean overridden,
                                               int page, int size) {
        StringBuilder query = new StringBuilder("1 = 1");
        Parameters parameters = new Parameters();
        if (highEnd != null) {
            query.append(" and highEnd = :highEnd");
            parameters.and("highEnd", highEnd);
        }
        if (collectionStatus != null) {
            query.append(" and collectionStatus = :collection");
            parameters.and("collection", collectionStatus);
        }
        if (overridden) {
            query.append(" and override is not null");
        }
        return find(query.toString(), Sort.descending("updatedAt").and("listingId"), parameters).page(page, size);
    }
}
