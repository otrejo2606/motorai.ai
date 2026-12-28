package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogEnums;
import ai.motoria.catalog.domain.CatalogPending;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence only, fixed JPQL with parameters. A pending name is unique by level and proposed code
 * ({@code ux_catalog_pending_level_code}); the inbox is served by {@code ix_catalog_pending_status}.
 */
@ApplicationScoped
public class CatalogPendingRepository implements PanacheRepositoryBase<CatalogPending, UUID> {

    public Optional<CatalogPending> findByCode(CatalogEnums.PendingLevel level, String proposedCode) {
        return find("level = ?1 and proposedCode = ?2", level, proposedCode).firstResultOptional();
    }

    public PanacheQuery<CatalogPending> page(CatalogEnums.PendingStatus status, int page, int size) {
        return find("status = ?1", Sort.ascending("createdAt").and("id"), status).page(page, size);
    }
}
