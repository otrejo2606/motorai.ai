package ai.motoria.parts.repository;

import ai.motoria.parts.domain.StoreSettlement;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class StoreSettlementRepository implements PanacheRepositoryBase<StoreSettlement, UUID> {

    public Optional<StoreSettlement> find(UUID storeId, String period) {
        return find("storeId = ?1 and period = ?2", storeId, period).firstResultOptional();
    }

    /** Newest first; both filters optional. */
    public List<StoreSettlement> search(UUID storeId, String period) {
        Sort sort = Sort.descending("period").and("generatedAt", Sort.Direction.Descending);
        if (storeId != null && period != null) {
            return list("storeId = ?1 and period = ?2", sort, storeId, period);
        }
        if (storeId != null) {
            return list("storeId", sort, storeId);
        }
        if (period != null) {
            return list("period", sort, period);
        }
        return listAll(sort);
    }
}
