package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.Reconciliation;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ReconciliationRepository implements PanacheRepositoryBase<Reconciliation, UUID> {

    public Optional<Reconciliation> find(UUID partnerId, String period) {
        return find("partnerId = ?1 and period = ?2", partnerId, period).firstResultOptional();
    }

    public List<Reconciliation> forPeriod(String period) {
        return list("period", Sort.ascending("partnerId"), period);
    }
}
