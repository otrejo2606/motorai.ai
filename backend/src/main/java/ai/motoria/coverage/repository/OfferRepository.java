package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.Offer;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class OfferRepository implements PanacheRepositoryBase<Offer, UUID> {

    public List<Offer> forRequest(UUID requestId) {
        return list("requestId", Sort.ascending("createdAt"), requestId);
    }

    public List<Offer> forRequests(Collection<UUID> requestIds) {
        return requestIds.isEmpty() ? List.of() : list("requestId in ?1", Sort.ascending("createdAt"), requestIds);
    }
}
