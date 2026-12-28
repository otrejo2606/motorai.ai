package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.CoverageProduct;
import ai.motoria.coverage.domain.PartnerRequest;
import ai.motoria.coverage.domain.RequestStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Persistence only. Queries use fixed fragments with named parameters. */
@ApplicationScoped
public class PartnerRequestRepository implements PanacheRepositoryBase<PartnerRequest, UUID> {

    /** Open, or already covered: a buyer cannot ask the same product again for the same vehicle. */
    public static final Set<RequestStatus> BLOCKING = EnumSet.complementOf(EnumSet.of(RequestStatus.DECLINED_BY_PARTNER,
            RequestStatus.DECLINED_BY_BUYER, RequestStatus.EXPIRED, RequestStatus.CANCELLED, RequestStatus.DISBURSED));

    public Optional<PartnerRequest> findForUpdate(UUID id) {
        return findByIdOptional(id, LockModeType.PESSIMISTIC_WRITE);
    }

    public Optional<PartnerRequest> findByCode(String code) {
        return find("code", code).firstResultOptional();
    }

    public Optional<PartnerRequest> findBlocking(UUID buyerId, String vehicleKey, CoverageProduct product) {
        return find("buyerId = :buyer and vehicleKey = :vehicle and product = :product and status in :statuses",
                Parameters.with("buyer", buyerId).and("vehicle", vehicleKey).and("product", product)
                        .and("statuses", BLOCKING)).firstResultOptional();
    }

    public Optional<PartnerRequest> findByCreditApplication(UUID applicationId) {
        return find("creditApplicationId", applicationId).firstResultOptional();
    }

    /**
     * Another request of the same buyer, partner, product and vehicle already reached coverage: a new closing on this
     * one would be a duplicate for the reconciliation (design D6).
     */
    public boolean coveredSiblingExists(PartnerRequest request) {
        return count("id <> :id and buyerId = :buyer and partnerId = :partner and product = :product"
                        + " and vehicleKey = :vehicle and status in :covered",
                Parameters.with("id", request.getId()).and("buyer", request.getBuyerId())
                        .and("partner", request.getPartnerId()).and("product", request.getProduct())
                        .and("vehicle", request.getVehicleKey())
                        .and("covered", EnumSet.of(RequestStatus.ISSUED, RequestStatus.ACTIVE, RequestStatus.DISBURSED)))
                > 0;
    }

    public List<PartnerRequest> forBuyer(UUID buyerId) {
        return list("buyerId", Sort.descending("createdAt"), buyerId);
    }

    /** Backoffice tray: oldest first. Without a status, every open request of the product (or of all products). */
    public PanacheQuery<PartnerRequest> tray(CoverageProduct product, RequestStatus status, int page, int size) {
        StringBuilder query = new StringBuilder("1 = 1");
        Parameters parameters = new Parameters();
        if (product != null) {
            query.append(" and product = :product");
            parameters.and("product", product);
        }
        if (status != null) {
            query.append(" and status = :status");
            parameters.and("status", status);
        } else {
            query.append(" and status in :open");
            parameters.and("open", EnumSet.of(RequestStatus.REQUESTED, RequestStatus.SENT, RequestStatus.QUOTED,
                    RequestStatus.ACCEPTED, RequestStatus.ELIGIBILITY_CHECK, RequestStatus.OFFERED,
                    RequestStatus.IN_REVIEW, RequestStatus.PREAPPROVED));
        }
        return find(query.toString(), Sort.ascending("createdAt"), parameters).page(page, size);
    }

    /** Requests by status, of one product or of all of them. */
    public Map<RequestStatus, Long> countByStatus(CoverageProduct product) {
        String query = "select r.status, count(r) from PartnerRequest r"
                + (product == null ? "" : " where r.product = :product") + " group by r.status";
        var typed = getEntityManager().createQuery(query, Object[].class);
        if (product != null) {
            typed.setParameter("product", product);
        }
        Map<RequestStatus, Long> counts = new EnumMap<>(RequestStatus.class);
        for (Object[] row : typed.getResultList()) {
            counts.put((RequestStatus) row[0], (Long) row[1]);
        }
        return counts;
    }

    /** Requests of the product that received at least one partner offer (a quote), whatever happened next. */
    public long countQuoted(CoverageProduct product) {
        return getEntityManager().createQuery("select count(r) from PartnerRequest r where r.product = :product"
                        + " and exists (select o.id from Offer o where o.requestId = r.id)", Long.class)
                .setParameter("product", product).getSingleResult();
    }
}
