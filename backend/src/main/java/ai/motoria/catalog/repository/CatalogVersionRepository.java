package ai.motoria.catalog.repository;

import ai.motoria.catalog.domain.CatalogVersion;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.Collection;
import java.util.List;

/**
 * Persistence only, fixed JPQL with parameters. The dependent list of a model is served by
 * {@code ix_catalog_version_model (model_code, year_from)} of V41; the year is filtered in memory
 * ({@code CatalogVersion.coversYear}) because a model has few versions.
 */
@ApplicationScoped
public class CatalogVersionRepository implements PanacheRepositoryBase<CatalogVersion, String> {

    public List<CatalogVersion> listByModel(String modelCode, boolean activeOnly) {
        Sort sort = Sort.ascending("yearFrom").and("name").and("code");
        if (activeOnly) {
            return list("modelCode = ?1 and active = true", sort, modelCode);
        }
        return list("modelCode = ?1", sort, modelCode);
    }

    public List<CatalogVersion> listActiveByModels(Collection<String> modelCodes) {
        if (modelCodes.isEmpty()) {
            return List.of();
        }
        return list("modelCode in ?1 and active = true", Sort.ascending("yearFrom").and("name").and("code"),
                modelCodes);
    }

    public List<CatalogVersion> listByCodes(Collection<String> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        return list("code in ?1", codes);
    }
}
