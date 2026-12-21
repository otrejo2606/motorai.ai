package ai.motoria.financing.repository;

import ai.motoria.financing.domain.FinancingSettlement;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class FinancingSettlementRepository implements PanacheRepositoryBase<FinancingSettlement, UUID> {

    public Optional<FinancingSettlement> find(UUID bankId, String period) {
        return find("bankId = ?1 and period = ?2", bankId, period).firstResultOptional();
    }

    /** Newest first; both filters optional. */
    public List<FinancingSettlement> search(UUID bankId, String period) {
        Sort sort = Sort.descending("period").and("generatedAt", Sort.Direction.Descending);
        if (bankId != null && period != null) {
            return list("bankId = ?1 and period = ?2", sort, bankId, period);
        }
        if (bankId != null) {
            return list("bankId", sort, bankId);
        }
        if (period != null) {
            return list("period", sort, period);
        }
        return listAll(sort);
    }
}
