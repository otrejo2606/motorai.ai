package ai.motoria.omniabrain.repository;

import ai.motoria.omniabrain.domain.IntegrationLogEntry;
import ai.motoria.omniabrain.domain.LogDirection;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

@ApplicationScoped
public class IntegrationLogRepository implements PanacheRepositoryBase<IntegrationLogEntry, UUID> {

    public PanacheQuery<IntegrationLogEntry> page(LogDirection direction, int page, int size) {
        PanacheQuery<IntegrationLogEntry> query = direction == null
                ? findAll(Sort.descending("at"))
                : find("direction", Sort.descending("at"), direction);
        return query.page(page, size);
    }
}
