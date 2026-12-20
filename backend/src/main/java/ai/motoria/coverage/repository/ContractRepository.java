package ai.motoria.coverage.repository;

import ai.motoria.coverage.domain.Contract;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class ContractRepository implements PanacheRepositoryBase<Contract, UUID> {

    public List<Contract> forHolder(UUID holderId) {
        return list("holderId", Sort.descending("startsAt"), holderId);
    }

    public Optional<Contract> findByRequest(UUID requestId) {
        return find("requestId", requestId).firstResultOptional();
    }
}
