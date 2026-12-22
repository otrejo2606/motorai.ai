package ai.motoria.highend.repository;

import ai.motoria.highend.domain.AdvisorRequest;
import ai.motoria.highend.domain.AdvisorRequestStatus;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class AdvisorRequestRepository implements PanacheRepositoryBase<AdvisorRequest, UUID> {

    public boolean hasOpen(UUID listingId, UUID buyerId) {
        return count("listingId = ?1 and buyerId = ?2 and status = ?3", listingId, buyerId, AdvisorRequestStatus.OPEN) > 0;
    }

    public PanacheQuery<AdvisorRequest> search(AdvisorRequestStatus status, int page, int size) {
        if (status == null) {
            return findAll(Sort.descending("createdAt")).page(page, size);
        }
        return find("status", Sort.descending("createdAt"), status).page(page, size);
    }
}
