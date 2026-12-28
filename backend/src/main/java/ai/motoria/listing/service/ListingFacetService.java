package ai.motoria.listing.service;

import ai.motoria.common.port.CatalogEntry;
import ai.motoria.common.port.CatalogPort;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.ListingFacetGroup;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.dto.ListingFacetsResponse;
import ai.motoria.listing.dto.ListingFacetsResponse.CatalogFacetCount;
import ai.motoria.listing.dto.ListingFacetsResponse.FacetCount;
import ai.motoria.listing.dto.ListingFacetsResponse.FlagCounts;
import ai.motoria.listing.dto.ListingFacetsResponse.ModelFacetCount;
import ai.motoria.listing.dto.ListingFacetsResponse.PriceStats;
import ai.motoria.listing.dto.ListingFacetsResponse.RangeStats;
import ai.motoria.listing.repository.ListingRepository;
import ai.motoria.listing.repository.ListingSearchSql;
import io.quarkus.cache.CacheResult;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Live facets of the public search (add-busqueda-dinamica, design D2 and D3): about 16 aggregate statements with GROUP
 * BY or {@code count(*) FILTER}, never one query per listing. The answer is kept in a short in-memory cache (Caffeine,
 * {@code quarkus.cache.caffeine."listing-facets".*}) keyed by the validated filter: equal searches inside that window
 * share one computation, and a new publication shows up when the entry expires.
 */
@ApplicationScoped
public class ListingFacetService {

    @Inject
    ListingRepository listingRepository;

    @Inject
    CatalogPort catalogPort;

    @CacheResult(cacheName = "listing-facets")
    @Transactional
    public ListingFacetsResponse facets(ListingFilter filter) {
        long total = listingRepository.countMatching(filter);
        List<FacetCount> brands = listingRepository.facetRows(ListingSearchSql.brandFacet(filter)).stream()
                .map(row -> new FacetCount(text(row[0]), count(row[1])))
                .toList();
        ListingSearchSql.Statement modelStatement = ListingSearchSql.modelFacet(filter);
        List<ModelFacetCount> models = modelStatement == null ? List.of()
                : listingRepository.facetRows(modelStatement).stream().map(ListingFacetService::model).toList();
        Object[] flags = listingRepository.singleRow(ListingSearchSql.flagFacets(filter));
        List<PriceStats> prices = listingRepository.facetRows(ListingSearchSql.priceStats(filter)).stream()
                .map(row -> new PriceStats(text(row[0]), decimal(row[1]), decimal(row[2]), count(row[3])))
                .toList();
        Object[] ranges = listingRepository.singleRow(ListingSearchSql.rangeStats(filter));
        Object[] certifications = listingRepository.singleRow(ListingSearchSql.certificationFacet(filter));
        CertificationLevel[] levels = CertificationLevel.values();
        List<FacetCount> certificationLevels = new ArrayList<>(levels.length);
        for (int index = 0; index < levels.length; index++) {
            certificationLevels.add(new FacetCount(levels[index].name(), count(column(certifications, index))));
        }
        return new ListingFacetsResponse(
                total,
                brands,
                models,
                catalog(ListingFacetGroup.PROVINCE, filter),
                catalog(ListingFacetGroup.FUEL, filter),
                catalog(ListingFacetGroup.TRANSMISSION, filter),
                catalog(ListingFacetGroup.DRIVETRAIN, filter),
                catalog(ListingFacetGroup.BODY_TYPE, filter),
                catalog(ListingFacetGroup.USAGE, filter),
                catalog(ListingFacetGroup.CARGO_BODY_TYPE, filter),
                catalog(ListingFacetGroup.EXTERIOR_COLOR, filter),
                catalog(ListingFacetGroup.CONDITION, filter),
                catalog(ListingFacetGroup.PLATE_DIGIT, filter),
                new FlagCounts(count(column(flags, 0)), count(column(flags, 1)), count(column(flags, 2)),
                        count(column(flags, 3)), count(column(flags, 4)), count(column(flags, 5)),
                        count(column(flags, 6))),
                prices,
                new RangeStats(integer(column(ranges, 0)), integer(column(ranges, 1))),
                new RangeStats(integer(column(ranges, 2)), integer(column(ranges, 3))),
                new RangeStats(integer(column(ranges, 4)), integer(column(ranges, 5))),
                List.copyOf(certificationLevels),
                makes(filter),
                catalogModels(filter),
                versions(filter));
    }

    // ---------- Catalog lists (add-catalogo-vehiculos, design D6) ----------

    private List<CatalogFacetCount> makes(ListingFilter filter) {
        Map<String, CatalogFacetCount> rows = new LinkedHashMap<>();
        for (Object[] row : listingRepository.facetRows(ListingSearchSql.makeFacet(filter))) {
            String key = text(row[0]);
            if (key != null && !key.isBlank()) {
                rows.put(key, new CatalogFacetCount(key, text(row[1]), null, null, null, false, count(row[2])));
            }
        }
        return mergeWithCatalog(rows, safeCatalog(catalogPort::activeMakes));
    }

    private List<CatalogFacetCount> catalogModels(ListingFilter filter) {
        ListingSearchSql.Statement statement = ListingSearchSql.catalogModelFacet(filter);
        if (statement == null) {
            return List.of();
        }
        Map<String, CatalogFacetCount> rows = new LinkedHashMap<>();
        for (Object[] row : listingRepository.facetRows(statement)) {
            String key = text(row[1]);
            if (key != null && !key.isBlank() && !key.endsWith(".")) {
                rows.put(key, new CatalogFacetCount(key, text(row[2]), text(row[0]), null, null, false,
                        count(row[3])));
            }
        }
        return mergeWithCatalog(rows, safeCatalog(() -> catalogPort.activeModels(filter.selectedMakeCodes())));
    }

    private List<CatalogFacetCount> versions(ListingFilter filter) {
        ListingSearchSql.Statement statement = ListingSearchSql.versionFacet(filter);
        if (statement == null) {
            return List.of();
        }
        Map<String, CatalogFacetCount> rows = new LinkedHashMap<>();
        for (Object[] row : listingRepository.facetRows(statement)) {
            String key = text(row[0]);
            if (key != null) {
                rows.put(key, new CatalogFacetCount(key, key, null, null, null, false, count(row[1])));
            }
        }
        return mergeWithCatalog(rows, safeCatalog(() -> catalogPort.activeVersions(filter.modelCodes())));
    }

    /**
     * Every active catalog entry with its count (0 when no listing has it), in the order of the catalog, then the keys of
     * listings that are not in the catalog (pending names), most published first.
     */
    static List<CatalogFacetCount> mergeWithCatalog(Map<String, CatalogFacetCount> rows, List<CatalogEntry> catalog) {
        List<CatalogFacetCount> merged = new ArrayList<>(catalog.size() + rows.size());
        Set<String> seen = new HashSet<>();
        for (CatalogEntry entry : catalog) {
            if (!seen.add(entry.code())) {
                continue;
            }
            CatalogFacetCount row = rows.get(entry.code());
            merged.add(new CatalogFacetCount(entry.code(), entry.name(), entry.parentCode(), entry.yearFrom(),
                    entry.yearTo(), true, row == null ? 0L : row.count()));
        }
        rows.values().stream()
                .filter(row -> !seen.contains(row.code()))
                .sorted(Comparator.comparingLong(CatalogFacetCount::count).reversed()
                        .thenComparing(CatalogFacetCount::code))
                .forEach(merged::add);
        return List.copyOf(merged);
    }

    /** The catalog never breaks the search: without it the lists only show what the listings have. */
    private static List<CatalogEntry> safeCatalog(Supplier<List<CatalogEntry>> read) {
        try {
            return read.get();
        } catch (RuntimeException exception) {
            Log.warnv("Catalog lists of the facets skipped | error={0}", exception.getClass().getSimpleName());
            return List.of();
        }
    }

    private List<FacetCount> catalog(ListingFacetGroup group, ListingFilter filter) {
        return listingRepository.facetRows(ListingSearchSql.catalogFacet(group, filter)).stream()
                .map(row -> new FacetCount(text(row[0]), count(row[1])))
                .toList();
    }

    static ModelFacetCount model(Object[] row) {
        String brand = text(row[0]);
        String model = text(row[1]);
        return new ModelFacetCount(brand, model, brand + ListingFilter.MODEL_SEPARATOR + model, count(row[2]));
    }

    private static Object column(Object[] row, int index) {
        return row != null && index < row.length ? row[index] : null;
    }

    static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    static long count(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    static Integer integer(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return value instanceof Number number ? BigDecimal.valueOf(number.doubleValue()) : null;
    }
}
