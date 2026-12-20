package ai.motoria.omniabrain.repository;

import ai.motoria.omniabrain.domain.AlertKind;
import ai.motoria.omniabrain.domain.IntegrationAlert;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.UUID;

@ApplicationScoped
public class IntegrationAlertRepository implements PanacheRepositoryBase<IntegrationAlert, UUID> {

    public boolean exists(AlertKind kind, UUID outboxId) {
        return count("kind = ?1 and outboxId = ?2", kind, outboxId) > 0;
    }

    public List<IntegrationAlert> list(boolean openOnly, int limit) {
        return (openOnly ? find("resolvedAt is null", Sort.descending("createdAt")) : findAll(Sort.descending("createdAt")))
                .page(0, limit).list();
    }

    public long countOpen() {
        return count("resolvedAt is null");
    }

    public List<IntegrationAlert> openFor(UUID outboxId) {
        return list("outboxId = ?1 and resolvedAt is null", outboxId);
    }
}
