package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.IncludedWarranty;
import ai.motoria.coverage.domain.IncludedWarrantyStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class IncludedWarrantyRepository implements PanacheRepositoryBase<IncludedWarranty, UUID> {

    public static final EnumSet<IncludedWarrantyStatus> OPEN = EnumSet.of(IncludedWarrantyStatus.PENDING_PAYMENT,
            IncludedWarrantyStatus.AWAITING_CERTIFICATION, IncludedWarrantyStatus.ON_SALE);

    public Optional<IncludedWarranty> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public Optional<IncludedWarranty> openForListing(UUID listingId) {
        return find("listingId = :listing and status in :open",
                Parameters.with("listing", listingId).and("open", OPEN)).firstResultOptional();
    }

    public List<IncludedWarranty> onSaleForListings(Collection<UUID> listingIds) {
        return listingIds.isEmpty() ? List.of() : list("listingId in :ids and status = :status",
                Parameters.with("ids", listingIds).and("status", IncludedWarrantyStatus.ON_SALE));
    }

    public List<IncludedWarranty> waiting(int limit) {
        return find("status in :statuses", Sort.ascending("updatedAt"), Parameters.with("statuses",
                EnumSet.of(IncludedWarrantyStatus.AWAITING_CERTIFICATION, IncludedWarrantyStatus.ON_SALE)))
                .page(0, limit).list();
    }

    public List<IncludedWarranty> forSeller(UUID sellerId) {
        return list("sellerId", Sort.descending("createdAt"), sellerId);
    }

    public PanacheQuery<IncludedWarranty> tray(IncludedWarrantyStatus status, int page, int size) {
        return (status == null ? findAll(Sort.descending("createdAt"))
                : find("status", Sort.descending("createdAt"), status)).page(page, size);
    }
}
