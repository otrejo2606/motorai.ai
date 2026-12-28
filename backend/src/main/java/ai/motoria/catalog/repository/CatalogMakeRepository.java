package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogMake;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;

/**
 * Persistence only, fixed JPQL with parameters. Makes are few (one or two hundred), so the lists are read whole and
 * cached by CatalogQueryService.
 */
@ApplicationScoped
public class CatalogMakeRepository implements PanacheRepositoryBase<CatalogMake, String> {

    public List<CatalogMake> listMakes(boolean activeOnly) {
        if (activeOnly) {
            return list("active = true", Sort.ascending("name").and("code"));
        }
        return listAll(Sort.ascending("name").and("code"));
    }

    /** Active makes of a manufacturer (the makes a WMI points to), served by {@code ix_catalog_make_manufacturer}. */
    public List<CatalogMake> listByManufacturer(String manufacturerCode) {
        return list("manufacturerCode = ?1 and active = true", Sort.ascending("name").and("code"), manufacturerCode);
    }

    public List<CatalogMake> listByCodes(Collection<String> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        return list("code in ?1", codes);
    }
}
