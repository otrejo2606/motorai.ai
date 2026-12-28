package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogChangeLog;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.UUID;

/**
 * Persistence only: the change log is append only ({@code ix_catalog_change_log_target} of V43 for the history).
 */
@ApplicationScoped
public class CatalogChangeLogRepository implements PanacheRepositoryBase<CatalogChangeLog, UUID> {
}
