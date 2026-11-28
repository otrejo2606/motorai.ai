package ai.motoria.notary.repository;

import ai.motoria.notary.domain.NotaryStatusChange;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class NotaryStatusChangeRepository implements PanacheRepositoryBase<NotaryStatusChange, UUID> {

    public List<NotaryStatusChange> listByApplication(UUID applicationId) {
        return find("applicationId", Sort.descending("changedAt"), applicationId).list();
    }
}
