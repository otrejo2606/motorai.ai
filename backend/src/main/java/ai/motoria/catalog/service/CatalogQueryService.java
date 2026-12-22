package ai.motoria.catalog.service;

import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.mapper.CatalogViewMapper;
import ai.motoria.catalog.repository.CatalogMakeRepository;
import ai.motoria.catalog.repository.CatalogModelRepository;
import ai.motoria.catalog.repository.CatalogVersionRepository;
import io.quarkus.cache.CacheResult;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.List;

/**
 * Cached reads of the active catalog (add-catalogo-vehiculos, design D7): the public dependent lists of the sell
 * portal, the search facets and the ADMIN pickers. Every write of {@link CatalogAdminService} and
 * {@link CatalogPendingService} invalidates these caches; the TTL of application.properties bounds the staleness of a
 * second instance.
 */
@ApplicationScoped
public class CatalogQueryService {

    public static final String MAKES_CACHE = "catalog-makes";
    public static final String MODELS_CACHE = "catalog-models";
    public static final String VERSIONS_CACHE = "catalog-versions";

    @Inject
    CatalogMakeRepository makeRepository;

    @Inject
    CatalogModelRepository modelRepository;

    @Inject
    CatalogVersionRepository versionRepository;

    @Inject
    CatalogMakeLogoService logoService;

    @CacheResult(cacheName = MAKES_CACHE)
    public List<CatalogViews.MakeView> activeMakes() {
        // add-logos-marcas: each make carries its logo only while the ADMIN keeps it enabled.
        return makeRepository.listMakes(true).stream()
                .map(make -> CatalogViewMapper.make(make, logoService::publicUrl, false)).toList();
    }

    @CacheResult(cacheName = MODELS_CACHE)
    public List<CatalogViews.ModelView> activeModels(String makeCode) {
        return modelRepository.listByMake(makeCode, true).stream().map(CatalogViewMapper::model).toList();
    }

    @CacheResult(cacheName = VERSIONS_CACHE)
    public List<CatalogViews.VersionView> activeVersions(String modelCode) {
        return versionRepository.listByModel(modelCode, true).stream().map(CatalogViewMapper::version).toList();
    }

    /**
     * Versions of the list sold in {@code year}; every one when the year is null. Applied by the callers on the cached
     * list (a call from inside this bean would skip the cache interceptor).
     */
    public static List<CatalogViews.VersionView> forYear(List<CatalogViews.VersionView> versions, Integer year) {
        return versions.stream().filter(version -> covers(version, year)).toList();
    }

    static boolean covers(CatalogViews.VersionView version, Integer year) {
        return year == null || (year >= version.yearFrom() && (version.yearTo() == null || year <= version.yearTo()));
    }
}
