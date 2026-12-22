package ai.motoria.parts.repository;

import ai.motoria.parts.domain.PartsStore;
import ai.motoria.parts.domain.StoreStatus;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class PartsStoreRepository implements PanacheRepositoryBase<PartsStore, UUID> {

    /** Pending first, then by name; status optional. */
    public List<PartsStore> search(StoreStatus status) {
        Sort sort = Sort.ascending("status").and("name");
        return status == null ? listAll(sort) : list("status", sort, status);
    }

    public List<PartsStore> ofApplicant(UUID applicantId) {
        return list("applicantId", Sort.descending("createdAt"), applicantId);
    }

    public List<PartsStore> byIds(List<UUID> ids) {
        return ids.isEmpty() ? List.of() : list("id in ?1", ids);
    }
}
