package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogWmi;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Optional;

/**
 * Persistence only: the WMI is read by its primary key.
 */
@ApplicationScoped
public class CatalogWmiRepository implements PanacheRepositoryBase<CatalogWmi, String> {

    public Optional<CatalogWmi> findActive(String wmi) {
        return findByIdOptional(wmi).filter(CatalogWmi::isActive);
    }
}
