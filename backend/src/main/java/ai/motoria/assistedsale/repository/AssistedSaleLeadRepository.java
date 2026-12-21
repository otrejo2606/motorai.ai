package ai.motoria.assistedsale.repository;

import ai.motoria.assistedsale.domain.AssistedSaleLead;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

/** Persistence only. */
@ApplicationScoped
public class AssistedSaleLeadRepository implements PanacheRepositoryBase<AssistedSaleLead, UUID> {

    public List<AssistedSaleLead> listByRequest(UUID requestId) {
        return list("requestId = :request", Sort.ascending("introducedOn", "createdAt"),
                Parameters.with("request", requestId));
    }

    public long countByRequest(UUID requestId) {
        return count("requestId = :request", Parameters.with("request", requestId));
    }
}
