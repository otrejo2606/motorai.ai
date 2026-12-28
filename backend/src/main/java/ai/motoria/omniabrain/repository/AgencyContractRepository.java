package ai.motoria.omniabrain.repository;

import ai.motoria.omniabrain.domain.AgencyContract;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class AgencyContractRepository implements PanacheRepositoryBase<AgencyContract, UUID> {

    public Optional<AgencyContract> lock(UUID dealerId) {
        return findByIdOptional(dealerId, LockModeType.PESSIMISTIC_WRITE);
    }

    public List<AgencyContract> recent(int limit) {
        return findAll(Sort.descending("updatedAt")).page(0, limit).list();
    }
}
