package ai.motoria.partner.repository;

import ai.motoria.partner.domain.Partner;
import ai.motoria.partner.domain.PartnerStatus;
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
public class PartnerRepository implements PanacheRepositoryBase<Partner, UUID> {

    /**
     * Locks the partner row so two bookings of the same partner never exceed its capacity (F2 design D7).
     */
    public Optional<Partner> findForBooking(UUID partnerId) {
        return findByIdOptional(partnerId, LockModeType.PESSIMISTIC_WRITE);
    }

    public PanacheQuery<Partner> findByStatus(PartnerStatus status, int page, int size) {
        return find("status", Sort.ascending("createdAt"), status).page(page, size);
    }

    /**
     * Public directory: ACTIVE partners, optionally by province.
     */
    public PanacheQuery<Partner> findActive(String province, int page, int size) {
        if (province == null || province.isBlank()) {
            return find("status = :status", Sort.ascending("legalName"), Parameters.with("status", PartnerStatus.ACTIVE))
                    .page(page, size);
        }
        return find("status = :status and province = :province", Sort.ascending("legalName"),
                Parameters.with("status", PartnerStatus.ACTIVE).and("province", province))
                .page(page, size);
    }

    public List<Partner> listByApplicant(UUID applicantId) {
        return list("applicantId", Sort.descending("createdAt"), applicantId);
    }
}
