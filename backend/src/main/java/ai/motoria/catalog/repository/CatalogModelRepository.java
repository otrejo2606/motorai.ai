package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogModel;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;

/**
 * Persistence only, fixed JPQL with parameters. The dependent list of a make is served by
 * {@code ix_catalog_model_make (make_code, name)} of V41.
 */
@ApplicationScoped
public class CatalogModelRepository implements PanacheRepositoryBase<CatalogModel, String> {

    public List<CatalogModel> listByMake(String makeCode, boolean activeOnly) {
        if (activeOnly) {
            return list("makeCode = ?1 and active = true", Sort.ascending("name").and("code"), makeCode);
        }
        return list("makeCode = ?1", Sort.ascending("name").and("code"), makeCode);
    }

    public List<CatalogModel> listActiveByMakes(Collection<String> makeCodes) {
        if (makeCodes.isEmpty()) {
            return List.of();
        }
        return list("makeCode in ?1 and active = true", Sort.ascending("name").and("code"), makeCodes);
    }

    public List<CatalogModel> listByCodes(Collection<String> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        return list("code in ?1", codes);
    }
}
