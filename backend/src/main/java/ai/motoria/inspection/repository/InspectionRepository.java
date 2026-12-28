package ai.motoria.inspection.repository;

import ai.motoria.inspection.domain.Inspection;
import ai.motoria.inspection.domain.InspectionStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence only. Queries use fixed fragments with named parameters.
 */
@ApplicationScoped
public class InspectionRepository implements PanacheRepositoryBase<Inspection, UUID> {

    /**
     * Locks the inspection row: the analysis and the analyst never write the same inspection at the same time.
     */
    public Optional<Inspection> findForUpdate(UUID inspectionId) {
        return findByIdOptional(inspectionId, LockModeType.PESSIMISTIC_WRITE);
    }

    public PanacheQuery<Inspection> findBySeller(UUID sellerId, UUID listingId, int page, int size) {
        if (listingId == null) {
            return find("sellerId = :seller", Sort.descending("createdAt"), Parameters.with("seller", sellerId))
                    .page(page, size);
        }
        return find("sellerId = :seller and listingId = :listing", Sort.descending("createdAt"),
                Parameters.with("seller", sellerId).and("listing", listingId))
                .page(page, size);
    }

    public PanacheQuery<Inspection> findByStatus(InspectionStatus status, int page, int size) {
        return find("status", Sort.ascending("updatedAt"), status).page(page, size);
    }

    public Optional<Inspection> findActiveByListing(UUID listingId) {
        return find("listingId = :listing and status in :statuses",
                Parameters.with("listing", listingId).and("statuses", InspectionStatus.ACTIVE))
                .firstResultOptional();
    }

    /** Completed inspections of a listing, latest decision first (add-sello-trust-verified). */
    public List<Inspection> listCompletedByListing(UUID listingId) {
        return find("listingId = :listing and status = :status", Sort.descending("decidedAt"),
                Parameters.with("listing", listingId).and("status", InspectionStatus.COMPLETED))
                .page(0, 20).list();
    }

    /** Completed inspections of a seller for a plate (add-mi-garaje), latest decision first. */
    public List<Inspection> listCompletedBySellerAndPlate(UUID sellerId, String plateKey) {
        return find("sellerId = :seller and status = :status and upper(plate) = :plate", Sort.descending("decidedAt"),
                Parameters.with("seller", sellerId).and("status", InspectionStatus.COMPLETED).and("plate", plateKey))
                .page(0, 20).list();
    }
}
