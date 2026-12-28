package ai.motoria.parts.repository;

import ai.motoria.parts.domain.StoreOperator;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class StoreOperatorRepository implements PanacheRepositoryBase<StoreOperator, StoreOperator.Key> {

    public Optional<UUID> storeOf(UUID userId) {
        return find("key.userId", userId).firstResultOptional().map(StoreOperator::getStoreId);
    }

    public List<UUID> userIds(UUID storeId) {
        return list("key.storeId", storeId).stream().map(StoreOperator::getUserId).toList();
    }
}
