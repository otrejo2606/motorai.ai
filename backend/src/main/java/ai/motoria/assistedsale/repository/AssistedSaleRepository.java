package ai.motoria.assistedsale.repository;

import ai.motoria.assistedsale.domain.AssistedSale;
import ai.motoria.assistedsale.domain.AssistedSaleStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence only. Queries use fixed fragments with named parameters. */
@ApplicationScoped
public class AssistedSaleRepository implements PanacheRepositoryBase<AssistedSale, UUID> {

    public Optional<AssistedSale> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<AssistedSale> listBySeller(UUID sellerId) {
        return list("sellerId = :seller", Sort.descending("createdAt"), Parameters.with("seller", sellerId));
    }

    public boolean hasOpen(UUID listingId) {
        return count("listingId = :listing and status in :open", Parameters.with("listing", listingId)
                .and("open", List.of(AssistedSaleStatus.REQUESTED, AssistedSaleStatus.ACTIVE))) > 0;
    }

    /** Newest first; all statuses when {@code status} is null. */
    public PanacheQuery<AssistedSale> page(AssistedSaleStatus status, int page, int size) {
        PanacheQuery<AssistedSale> query = status == null ? findAll(Sort.descending("createdAt"))
                : find("status = :status", Sort.descending("createdAt"), Parameters.with("status", status));
        return query.page(page, size);
    }
}
