package ai.motoria.listing.repository;

import ai.motoria.common.domain.GeoPoint;
import ai.motoria.listing.domain.CertificationLevel;
import ai.motoria.listing.domain.ListingFacetGroup;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.domain.SearchOrigin;
import ai.motoria.listing.domain.TrustLevel;
import ai.motoria.listing.domain.VehicleFeature;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * SQL of the public search and its facets (add-busqueda-dinamica, design D2 and D3). Pure: it only builds text, the
 * repository runs it. Every statement is assembled from the fixed fragments of this class; the values of the filter
 * only travel as named parameters (never inside the SQL text), and column names come from constants chosen by a
 * switch, never from the request.
 * <p>
 * Native SQL instead of JPQL because the "all these features" filter uses the jsonb containment operator (served by the
 * GIN index of V13) and the facets use {@code count(*) FILTER (WHERE ...)}. Only PUBLISHED listings are ever read.
 */
public final class ListingSearchSql {

    /** SQL text and its named parameters. */
    public record Statement(String sql, Map<String, Object> parameters) {
    }

    static final String FROM_PUBLISHED = " FROM listing.listing l WHERE l.status = 'PUBLISHED'";

    /** Brand, model and title without accents and in lower case, for the free text. */
    static final String SEARCHABLE_TEXT =
            "translate(lower(coalesce(l.brand, '') || ' ' || coalesce(l.model, '') || ' ' || coalesce(l.title, '')), "
                    + ":accentFrom, :accentTo)";

    /** One fixed fragment per word of the free text: at most {@link #MAX_TEXT_TOKENS} words. */
    static final String[] TEXT_FRAGMENTS = {
            " AND " + SEARCHABLE_TEXT + " LIKE :text0",
            " AND " + SEARCHABLE_TEXT + " LIKE :text1",
            " AND " + SEARCHABLE_TEXT + " LIKE :text2",
            " AND " + SEARCHABLE_TEXT + " LIKE :text3",
            " AND " + SEARCHABLE_TEXT + " LIKE :text4"};

    static final String[] TEXT_PARAMETERS = {"text0", "text1", "text2", "text3", "text4"};

    public static final int MAX_TEXT_TOKENS = TEXT_FRAGMENTS.length;

    /** Accented lower-case letters and their plain letter, as SQL parameters (no literal in the SQL text). */
    static final String ACCENT_FROM = new String(
            new int[] {0xE1, 0xE9, 0xED, 0xF3, 0xFA, 0xFC, 0xF1, 0xE0, 0xE8, 0xEC, 0xF2, 0xF9}, 0, 12);
    static final String ACCENT_TO = "aeiouunaeiou";

    /**
     * Accented letters (upper and lower case) and their plain upper-case letter, for the slug of a text
     * (add-catalogo-vehiculos, design D6). Code points, so the source stays pure ASCII.
     */
    static final String SLUG_FROM = new String(new int[] {
            0xC1, 0xC0, 0xC2, 0xC4, 0xC3, 0xC5, 0xC9, 0xC8, 0xCA, 0xCB, 0xCD, 0xCC, 0xCE, 0xCF,
            0xD3, 0xD2, 0xD4, 0xD6, 0xD5, 0xDA, 0xD9, 0xDB, 0xDC, 0xD1, 0xC7,
            0xE1, 0xE0, 0xE2, 0xE4, 0xE3, 0xE5, 0xE9, 0xE8, 0xEA, 0xEB, 0xED, 0xEC, 0xEE, 0xEF,
            0xF3, 0xF2, 0xF4, 0xF6, 0xF5, 0xFA, 0xF9, 0xFB, 0xFC, 0xF1, 0xE7}, 0, 50);
    static final String SLUG_TO = "AAAAAAEEEEIIIIOOOOOUUUUNC" + "AAAAAAEEEEIIIIOOOOOUUUUNC";

    /**
     * Slug of the brand and of the model text, as {@code VehicleCatalogCodes.slug} builds a code: upper case, accents
     * removed, every run of other characters turned into one hyphen, hyphens trimmed at both ends.
     */
    static final String SLUG_BRAND = "btrim(regexp_replace(translate(upper(coalesce(l.brand, '')), :slugFrom, :slugTo),"
            + " '[^A-Z0-9]+', '-', 'g'), '-')";
    static final String SLUG_MODEL = "btrim(regexp_replace(translate(upper(coalesce(l.model, '')), :slugFrom, :slugTo),"
            + " '[^A-Z0-9]+', '-', 'g'), '-')";

    /** Catalog make of a listing: its code, or the slug of its brand when it has no code (text fallback). */
    static final String MAKE_KEY = "coalesce(l.catalog_make_code, " + SLUG_BRAND + ")";

    /** Catalog model of a listing: its code, or make and slug of its model text when it has no code. */
    static final String MODEL_KEY = "coalesce(l.catalog_model_code, " + MAKE_KEY + " || '.' || " + SLUG_MODEL + ")";

    static final String SINGLE_OWNER_JSON = jsonArray(List.of(VehicleFeature.SINGLE_OWNER.name()));

    /**
     * Inspection certificate of at least a level and still valid (add-inspeccion-ia-certificacion design D9). The
     * validity uses the database clock, so the filter carries no instant and stays a stable key of the facet cache.
     */
    static final String CERTIFICATION_CONDITION =
            " AND l.certification_rank >= :minCertificationRank AND l.certified_until > CURRENT_TIMESTAMP";

    /** Facet of the certification: one fixed fragment per level, in the order of {@link CertificationLevel}. */
    static final String[] CERTIFICATION_FACET_FRAGMENTS = {
            " AND l.certification_rank >= :certificationRankAi AND l.certified_until > CURRENT_TIMESTAMP",
            " AND l.certification_rank >= :certificationRankPartner AND l.certified_until > CURRENT_TIMESTAMP",
            " AND l.certification_rank >= :certificationRankMotoria AND l.certified_until > CURRENT_TIMESTAMP"};

    static final String[] CERTIFICATION_FACET_PARAMETERS =
            {"certificationRankAi", "certificationRankPartner", "certificationRankMotoria"};

    /**
     * Great-circle distance in km between the approximate point of the listing and the buyer's point (haversine,
     * add-ubicacion-cercania). Null when the listing has no place. Plain SQL functions: no PostGIS.
     */
    static final String DISTANCE_KM = "(2 * " + GeoPoint.EARTH_RADIUS_KM + " * asin(least(1, sqrt("
            + "power(sin(radians(l.approx_latitude - :originLat) / 2), 2)"
            + " + cos(radians(:originLat)) * cos(radians(l.approx_latitude))"
            + " * power(sin(radians(l.approx_longitude - :originLng) / 2), 2)))))";

    /**
     * «A menos de N km»: the bounding box first (cheap, served by ix_listing_published_place), then the exact distance.
     */
    static final String RADIUS_CONDITION = " AND l.approx_latitude BETWEEN :originMinLat AND :originMaxLat"
            + " AND l.approx_longitude BETWEEN :originMinLng AND :originMaxLng AND " + DISTANCE_KM + " <= :originRadiusKm";

    /** Price that orders the search: in colones, hidden for «Precio a consultar» (its place would reveal it). */
    static final String SORT_PRICE = "CASE WHEN l.price_on_request THEN NULL ELSE l.price_crc END";

    private ListingSearchSql() {
    }

    /**
     * Column of the price range (audit finding 5, V122): the price of every listing in the currency the buyer chose.
     * A constant chosen by the currency, never request text; an unknown currency matches nothing.
     */
    static String priceColumn(String currency) {
        if ("USD".equals(currency)) {
            return "l.price_usd";
        }
        return "CRC".equals(currency) ? "l.price_crc" : null;
    }

    private static void originParameters(SearchOrigin origin, Map<String, Object> parameters) {
        parameters.put("originLat", origin.point().latitude());
        parameters.put("originLng", origin.point().longitude());
    }

    // ---------- Search ----------

    public static Statement searchIds(ListingFilter filter, ListingSort sort) {
        Statement where = where(filter, Set.of());
        if (sort == ListingSort.DISTANCE && filter.origin() != null) {
            // add-ubicacion-cercania: nearest first; listings without a place last.
            Map<String, Object> parameters = new HashMap<>(where.parameters());
            originParameters(filter.origin(), parameters);
            return new Statement("SELECT l.id" + FROM_PUBLISHED + where.sql() + " ORDER BY " + DISTANCE_KM
                    + " ASC NULLS LAST, l.id", parameters);
        }
        return new Statement("SELECT l.id" + FROM_PUBLISHED + where.sql() + " ORDER BY " + orderBy(sort),
                where.parameters());
    }

    public static Statement count(ListingFilter filter) {
        Statement where = where(filter, Set.of());
        return new Statement("SELECT count(*)" + FROM_PUBLISHED + where.sql(), where.parameters());
    }

    static String orderBy(ListingSort sort) {
        ListingSort effective = sort == null ? ListingSort.RELEVANCE : sort;
        return switch (effective) {
            // add-inspeccion-ia-certificacion: certified listings first (served by ix_listing_published_relevance, V25).
            case RELEVANCE -> "l.certification_rank DESC, l.trust_level DESC, l.published_at DESC NULLS LAST, l.id";
            case NEWEST -> "l.published_at DESC NULLS LAST, l.id";
            // «Precio a consultar» listings go last, among themselves by id: their place would reveal the price.
            // Audit finding 5: by the price in colones (V122), so colones and dollars are compared by value. A listing
            // not normalized yet goes after the priced ones (NULLS LAST in both directions).
            case PRICE_ASC -> "l.price_on_request, " + SORT_PRICE + " ASC NULLS LAST, l.id";
            case PRICE_DESC -> "l.price_on_request, " + SORT_PRICE + " DESC NULLS LAST, l.id";
            case YEAR_DESC -> "l.model_year DESC NULLS LAST, l.id";
            case YEAR_ASC -> "l.model_year ASC NULLS LAST, l.id";
            case MILEAGE_ASC -> "l.mileage ASC, l.id";
            // Without a buyer point there is no distance: the default order (searchIds handles the point).
            case DISTANCE -> orderBy(ListingSort.RELEVANCE);
        };
    }

    // ---------- Facets ----------

    /**
     * Count per value of a catalog group, with every filter except the group's own. Only values with listings come
     * back; the portal knows the whole catalog and shows the rest with 0.
     */
    public static Statement catalogFacet(ListingFacetGroup group, ListingFilter filter) {
        String column = facetColumn(group);
        Statement where = where(filter, Set.of(group));
        return new Statement("SELECT " + column + ", count(*)" + FROM_PUBLISHED + where.sql()
                + " AND " + column + " IS NOT NULL GROUP BY " + column + " ORDER BY count(*) DESC, " + column,
                where.parameters());
    }

    /**
     * Every brand with published listings, most published first: the count follows the other filters (without brand
     * and model) and can be 0, so a brand never disappears from the list while the buyer keeps filtering.
     */
    public static Statement brandFacet(ListingFilter filter) {
        Statement where = where(filter, Set.of(ListingFacetGroup.BRAND, ListingFacetGroup.MODEL));
        return new Statement("SELECT min(l.brand), count(*) FILTER (WHERE TRUE" + where.sql() + ")" + FROM_PUBLISHED
                + " AND l.brand IS NOT NULL GROUP BY lower(l.brand) ORDER BY 2 DESC, 1", where.parameters());
    }

    /**
     * Models of the chosen brands (alone or through one of their models), grouped by brand, with the count under the
     * other filters (can be 0). Null when no brand is chosen: there is nothing to list.
     */
    public static Statement modelFacet(ListingFilter filter) {
        List<String> brands = filter.selectedBrands();
        if (brands.isEmpty()) {
            return null;
        }
        Statement where = where(filter, Set.of(ListingFacetGroup.BRAND, ListingFacetGroup.MODEL));
        Map<String, Object> parameters = new HashMap<>(where.parameters());
        parameters.put("facetBrands", brands);
        return new Statement("SELECT min(l.brand), min(l.model), count(*) FILTER (WHERE TRUE" + where.sql() + ")"
                + FROM_PUBLISHED + " AND lower(l.brand) IN (:facetBrands) AND l.model IS NOT NULL"
                + " GROUP BY lower(l.brand), lower(l.model) ORDER BY 1, 3 DESC, 2", parameters);
    }

    /**
     * Catalog makes with published listings (add-catalogo-vehiculos, design D6): key (code or slug of the brand), one
     * brand text and the count under the other filters (without make, model and version, so it can be 0). The service
     * adds the active makes of the catalog without listings, with 0.
     */
    public static Statement makeFacet(ListingFilter filter) {
        Statement where = where(filter,
                Set.of(ListingFacetGroup.BRAND, ListingFacetGroup.MODEL, ListingFacetGroup.VERSION));
        Map<String, Object> parameters = withSlug(where.parameters());
        return new Statement("SELECT " + MAKE_KEY + ", min(l.brand), count(*) FILTER (WHERE TRUE" + where.sql() + ")"
                + FROM_PUBLISHED + " AND (l.catalog_make_code IS NOT NULL OR l.brand IS NOT NULL)"
                + " GROUP BY 1 ORDER BY 3 DESC, 1", parameters);
    }

    /**
     * Catalog models of the chosen makes (alone or through one of their models): make key, model key, one model text
     * and the count under the other filters (can be 0). Null when no make is chosen.
     */
    public static Statement catalogModelFacet(ListingFilter filter) {
        List<String> makes = filter.selectedMakeCodes();
        if (makes.isEmpty()) {
            return null;
        }
        Statement where = where(filter,
                Set.of(ListingFacetGroup.BRAND, ListingFacetGroup.MODEL, ListingFacetGroup.VERSION));
        Map<String, Object> parameters = withSlug(where.parameters());
        parameters.put("facetMakes", makes);
        return new Statement("SELECT " + MAKE_KEY + ", " + MODEL_KEY + ", min(l.model), count(*) FILTER (WHERE TRUE"
                + where.sql() + ")" + FROM_PUBLISHED + " AND " + MAKE_KEY + " IN (:facetMakes)"
                + " AND (l.catalog_model_code IS NOT NULL OR l.model IS NOT NULL)"
                + " GROUP BY 1, 2 ORDER BY 1, 4 DESC, 2", parameters);
    }

    /**
     * Versions of the chosen catalog models: code and count under the other filters (without version, can be 0). Only
     * listings with a version code count: a version has no text fallback. Null when no model is chosen.
     */
    public static Statement versionFacet(ListingFilter filter) {
        if (filter.modelCodes().isEmpty()) {
            return null;
        }
        Statement where = where(filter, Set.of(ListingFacetGroup.VERSION));
        Map<String, Object> parameters = new HashMap<>(where.parameters());
        parameters.put("facetModels", filter.modelCodes());
        return new Statement("SELECT l.catalog_version_code, count(*) FILTER (WHERE TRUE" + where.sql() + ")"
                + FROM_PUBLISHED + " AND l.catalog_model_code IN (:facetModels) AND l.catalog_version_code IS NOT NULL"
                + " GROUP BY 1 ORDER BY 2 DESC, 1", parameters);
    }

    private static Map<String, Object> withSlug(Map<String, Object> parameters) {
        Map<String, Object> all = new HashMap<>(parameters);
        all.put("slugFrom", SLUG_FROM);
        all.put("slugTo", SLUG_TO);
        return all;
    }

    /**
     * One-tap filters (marchamo, RTV, single owner, trade-in, negotiable, certified and, since add-citas-y-compraventa,
     * notarial transfer included): how many listings would match if each one were added to the other filters. One row
     * with seven counts.
     */
    public static Statement flagFacets(ListingFilter filter) {
        Map<String, Object> parameters = new HashMap<>();
        StringBuilder sql = new StringBuilder("SELECT ");
        sql.append(flagCount(filter, ListingFacetGroup.TAX_PAID, " AND l.tax_paid = TRUE", parameters)).append(", ");
        sql.append(flagCount(filter, ListingFacetGroup.INSPECTION_CURRENT, " AND l.inspection_current = TRUE", parameters))
                .append(", ");
        sql.append(flagCount(filter, ListingFacetGroup.SINGLE_OWNER,
                " AND l.vehicle_features @> CAST(:singleOwnerFeature AS jsonb)", parameters)).append(", ");
        sql.append(flagCount(filter, ListingFacetGroup.ACCEPTS_TRADE_IN, " AND l.accepts_trade_in = TRUE", parameters))
                .append(", ");
        sql.append(flagCount(filter, ListingFacetGroup.NEGOTIABLE, " AND l.negotiable = TRUE", parameters)).append(", ");
        sql.append(flagCount(filter, ListingFacetGroup.CERTIFIED, " AND l.trust_level = :certifiedLevel", parameters))
                .append(", ");
        sql.append(flagCount(filter, ListingFacetGroup.NOTARIAL_TRANSFER, " AND l.includes_notarial_transfer = TRUE",
                parameters));
        parameters.put("singleOwnerFeature", SINGLE_OWNER_JSON);
        parameters.put("certifiedLevel", TrustLevel.REGISTRY_VERIFIED.name());
        sql.append(FROM_PUBLISHED);
        return new Statement(sql.toString(), parameters);
    }

    /**
     * Certification levels (add-inspeccion-ia-certificacion): for each level, the listings with a valid certificate of
     * at least that level under every filter except the certification. One row with one count per level, in the
     * order of {@link CertificationLevel}.
     */
    public static Statement certificationFacet(ListingFilter filter) {
        Statement where = where(filter, Set.of(ListingFacetGroup.CERTIFICATION));
        Map<String, Object> parameters = new HashMap<>(where.parameters());
        StringBuilder sql = new StringBuilder("SELECT ");
        CertificationLevel[] levels = CertificationLevel.values();
        for (int index = 0; index < levels.length; index++) {
            if (index > 0) {
                sql.append(", ");
            }
            sql.append("count(*) FILTER (WHERE TRUE").append(where.sql()).append(CERTIFICATION_FACET_FRAGMENTS[index])
                    .append(')');
            parameters.put(CERTIFICATION_FACET_PARAMETERS[index], levels[index].rank());
        }
        sql.append(FROM_PUBLISHED);
        return new Statement(sql.toString(), parameters);
    }

    /** Price of a listing in the currency of the row of {@link #priceStats}. */
    static final String STATS_PRICE = "CASE c.currency WHEN 'CRC' THEN p.price_crc ELSE p.price_usd END";

    /**
     * Minimum and maximum price in each currency, without the price filter. Rows: currency, min, max, count. Since the
     * audit finding 5 every row covers the listings of both currencies (each one with its price in the currency of
     * the row, V122), as the price range does; the count is the number of listings with a public price.
     */
    public static Statement priceStats(ListingFilter filter) {
        Statement where = where(filter, Set.of(ListingFacetGroup.PRICE));
        // The range of the slider never includes a hidden price («Precio a consultar»).
        return new Statement("SELECT c.currency, min(" + STATS_PRICE + "), max(" + STATS_PRICE + "), count("
                + STATS_PRICE + ") FROM (SELECT l.price_crc, l.price_usd" + FROM_PUBLISHED
                + " AND NOT l.price_on_request" + where.sql() + ") p"
                + " CROSS JOIN (VALUES ('CRC'), ('USD')) AS c(currency)"
                + " GROUP BY c.currency HAVING count(" + STATS_PRICE + ") > 0 ORDER BY c.currency",
                where.parameters());
    }

    /**
     * Minimum and maximum year, mileage and displacement, each one without its own range. One row with six values.
     */
    public static Statement rangeStats(ListingFilter filter) {
        Map<String, Object> parameters = new HashMap<>();
        String year = filtered(filter, ListingFacetGroup.YEAR, parameters);
        String mileage = filtered(filter, ListingFacetGroup.MILEAGE, parameters);
        String displacement = filtered(filter, ListingFacetGroup.DISPLACEMENT, parameters);
        String sql = "SELECT min(l.model_year)" + year + ", max(l.model_year)" + year
                + ", min(l.mileage)" + mileage + ", max(l.mileage)" + mileage
                + ", min(l.engine_displacement_cc)" + displacement + ", max(l.engine_displacement_cc)" + displacement
                + FROM_PUBLISHED;
        return new Statement(sql, parameters);
    }

    private static String flagCount(ListingFilter filter, ListingFacetGroup group, String condition,
                                    Map<String, Object> parameters) {
        Statement where = where(filter, Set.of(group));
        parameters.putAll(where.parameters());
        return "count(*) FILTER (WHERE TRUE" + where.sql() + condition + ")";
    }

    private static String filtered(ListingFilter filter, ListingFacetGroup group, Map<String, Object> parameters) {
        Statement where = where(filter, Set.of(group));
        parameters.putAll(where.parameters());
        return " FILTER (WHERE TRUE" + where.sql() + ")";
    }

    static String facetColumn(ListingFacetGroup group) {
        return switch (group) {
            case PROVINCE -> "l.province";
            case FUEL -> "l.fuel";
            case TRANSMISSION -> "l.transmission";
            case DRIVETRAIN -> "l.drivetrain";
            case BODY_TYPE -> "l.body_type";
            case USAGE -> "l.vehicle_usage";
            case CARGO_BODY_TYPE -> "l.cargo_body_type";
            case EXTERIOR_COLOR -> "l.exterior_color";
            case CONDITION -> "l.vehicle_condition";
            case PLATE_DIGIT -> "l.plate_last_digit";
            default -> throw new IllegalArgumentException("Not a catalog facet: " + group);
        };
    }

    // ---------- Conditions ----------

    /**
     * Conditions of the filter as {@code " AND ..."} fragments, leaving out the groups in {@code excluded}. Each named
     * parameter belongs to a single group and always carries the same value, so statements built with different
     * exclusions can share one parameter map.
     */
    public static Statement where(ListingFilter filter, Set<ListingFacetGroup> excluded) {
        StringBuilder sql = new StringBuilder();
        Map<String, Object> parameters = new HashMap<>();

        brandAndModel(filter, excluded, sql, parameters);
        if (!filter.versionCodes().isEmpty() && !excluded.contains(ListingFacetGroup.VERSION)) {
            sql.append(" AND l.catalog_version_code IN (:versionCodes)");
            parameters.put("versionCodes", filter.versionCodes());
        }
        in(filter.provinces(), excluded, ListingFacetGroup.PROVINCE, " AND l.province IN (:provinces)", "provinces",
                sql, parameters);
        in(filter.fuels(), excluded, ListingFacetGroup.FUEL, " AND l.fuel IN (:fuels)", "fuels", sql, parameters);
        in(filter.transmissions(), excluded, ListingFacetGroup.TRANSMISSION, " AND l.transmission IN (:transmissions)",
                "transmissions", sql, parameters);
        in(filter.drivetrains(), excluded, ListingFacetGroup.DRIVETRAIN, " AND l.drivetrain IN (:drivetrains)",
                "drivetrains", sql, parameters);
        if (!filter.categories().isEmpty()) {
            // Kind of vehicle (add-motos-cuadraciclos): a section of the site, never a facet, so it is always applied.
            sql.append(" AND l.category IN (:categories)");
            parameters.put("categories", filter.categories().stream().map(Enum::name).toList());
        }
        // Shortcuts of add-atajos-agencia-premium: always applied, never facets. «Premium» is the «Gama alta» segment
        // of add-gama-alta-coleccion: rules managed in the backoffice, decided by the high-end module.
        if (filter.premium()) {
            sql.append(" AND l.high_end");
        }
        if (filter.sellerKind() != null) {
            sql.append(" AND l.seller_kind = :sellerKind");
            parameters.put("sellerKind", filter.sellerKind().name());
        }
        if (filter.stock() != null) {
            sql.append(" AND l.stock = :stock");
            parameters.put("stock", filter.stock().name());
        }
        in(filter.bodyTypes(), excluded, ListingFacetGroup.BODY_TYPE, " AND l.body_type IN (:bodyTypes)", "bodyTypes",
                sql, parameters);
        in(filter.usages(), excluded, ListingFacetGroup.USAGE, " AND l.vehicle_usage IN (:usages)", "usages", sql,
                parameters);
        in(filter.cargoBodyTypes(), excluded, ListingFacetGroup.CARGO_BODY_TYPE,
                " AND l.cargo_body_type IN (:cargoBodyTypes)", "cargoBodyTypes", sql, parameters);
        in(filter.exteriorColors(), excluded, ListingFacetGroup.EXTERIOR_COLOR,
                " AND l.exterior_color IN (:exteriorColors)", "exteriorColors", sql, parameters);
        in(filter.conditions(), excluded, ListingFacetGroup.CONDITION, " AND l.vehicle_condition IN (:conditions)",
                "conditions", sql, parameters);
        if (!filter.plateLastDigits().isEmpty() && !excluded.contains(ListingFacetGroup.PLATE_DIGIT)) {
            sql.append(" AND l.plate_last_digit IN (:plateDigits)");
            parameters.put("plateDigits", new ArrayList<>(filter.plateLastDigits()));
        }
        if (!filter.features().isEmpty() && !excluded.contains(ListingFacetGroup.FEATURE)) {
            sql.append(" AND l.vehicle_features @> CAST(:features AS jsonb)");
            parameters.put("features", jsonArray(filter.features().stream().map(Enum::name).toList()));
        }
        if (filter.singleOwner() && !excluded.contains(ListingFacetGroup.SINGLE_OWNER)) {
            sql.append(" AND l.vehicle_features @> CAST(:singleOwnerFeature AS jsonb)");
            parameters.put("singleOwnerFeature", SINGLE_OWNER_JSON);
        }
        if (filter.hasPriceRange() && !excluded.contains(ListingFacetGroup.PRICE)) {
            // «Precio a consultar»: a hidden price never answers a price range (it would reveal it).
            // The range is in the currency the buyer chose and matches listings of both currencies by value.
            String column = priceColumn(filter.currency());
            if (column == null) {
                sql.append(" AND FALSE");
            } else {
                sql.append(" AND NOT l.price_on_request");
                if (filter.minPrice() != null) {
                    sql.append(" AND ").append(column).append(" >= :minPrice");
                    parameters.put("minPrice", filter.minPrice());
                }
                if (filter.maxPrice() != null) {
                    sql.append(" AND ").append(column).append(" <= :maxPrice");
                    parameters.put("maxPrice", filter.maxPrice());
                }
            }
        }
        if (!excluded.contains(ListingFacetGroup.YEAR)) {
            bound(filter.yearFrom(), " AND l.model_year >= :yearFrom", "yearFrom", sql, parameters);
            bound(filter.yearTo(), " AND l.model_year <= :yearTo", "yearTo", sql, parameters);
        }
        if (!excluded.contains(ListingFacetGroup.MILEAGE)) {
            bound(filter.minMileage(), " AND l.mileage >= :minMileage", "minMileage", sql, parameters);
            bound(filter.maxMileage(), " AND l.mileage <= :maxMileage", "maxMileage", sql, parameters);
        }
        if (!excluded.contains(ListingFacetGroup.DISPLACEMENT)) {
            bound(filter.minDisplacement(), " AND l.engine_displacement_cc >= :minDisplacement", "minDisplacement",
                    sql, parameters);
            bound(filter.maxDisplacement(), " AND l.engine_displacement_cc <= :maxDisplacement", "maxDisplacement",
                    sql, parameters);
        }
        if (!excluded.contains(ListingFacetGroup.SEATS)) {
            bound(filter.minSeats(), " AND l.seats >= :minSeats", "minSeats", sql, parameters);
        }
        if (!excluded.contains(ListingFacetGroup.CARGO_CAPACITY)) {
            bound(filter.minCargoCapacityKg(), " AND l.cargo_capacity_kg >= :minCargoCapacityKg",
                    "minCargoCapacityKg", sql, parameters);
        }
        flag(filter.taxPaid(), excluded, ListingFacetGroup.TAX_PAID, " AND l.tax_paid = TRUE", sql);
        flag(filter.inspectionCurrent(), excluded, ListingFacetGroup.INSPECTION_CURRENT,
                " AND l.inspection_current = TRUE", sql);
        flag(filter.acceptsTradeIn(), excluded, ListingFacetGroup.ACCEPTS_TRADE_IN, " AND l.accepts_trade_in = TRUE",
                sql);
        flag(filter.negotiable(), excluded, ListingFacetGroup.NEGOTIABLE, " AND l.negotiable = TRUE", sql);
        flag(filter.notarialTransfer(), excluded, ListingFacetGroup.NOTARIAL_TRANSFER,
                " AND l.includes_notarial_transfer = TRUE", sql);
        if (filter.certified() && !excluded.contains(ListingFacetGroup.CERTIFIED)) {
            sql.append(" AND l.trust_level = :certifiedLevel");
            parameters.put("certifiedLevel", TrustLevel.REGISTRY_VERIFIED.name());
        }
        if (filter.trustLevel() != null && !excluded.contains(ListingFacetGroup.TRUST_LEVEL)) {
            sql.append(" AND l.trust_level = :trustLevel");
            parameters.put("trustLevel", filter.trustLevel().name());
        }
        if (filter.certification() != null && !excluded.contains(ListingFacetGroup.CERTIFICATION)) {
            sql.append(CERTIFICATION_CONDITION);
            parameters.put("minCertificationRank", filter.certification().rank());
        }
        if (filter.origin() != null && filter.origin().hasRadius()) {
            // add-ubicacion-cercania: always applied, never a facet (like the category).
            SearchOrigin origin = filter.origin();
            GeoPoint.BoundingBox box = origin.point().boundingBox(origin.radiusKm());
            sql.append(RADIUS_CONDITION);
            originParameters(origin, parameters);
            parameters.put("originMinLat", box.minLatitude());
            parameters.put("originMaxLat", box.maxLatitude());
            parameters.put("originMinLng", box.minLongitude());
            parameters.put("originMaxLng", box.maxLongitude());
            parameters.put("originRadiusKm", origin.radiusKm().doubleValue());
        }
        if (!filter.textTokens().isEmpty() && !excluded.contains(ListingFacetGroup.TEXT)) {
            int tokens = Math.min(filter.textTokens().size(), MAX_TEXT_TOKENS);
            for (int index = 0; index < tokens; index++) {
                sql.append(TEXT_FRAGMENTS[index]);
                parameters.put(TEXT_PARAMETERS[index], "%" + filter.textTokens().get(index) + "%");
            }
            parameters.put("accentFrom", ACCENT_FROM);
            parameters.put("accentTo", ACCENT_TO);
        }
        return new Statement(sql.toString(), parameters);
    }

    /**
     * Brand and model as one hierarchical group (design D1): a listing matches when its brand was chosen alone, when
     * its brand and model were chosen as a pair, or when its model was chosen without a brand. With MODEL excluded
     * (model facet) only the chosen brands remain.
     */
    private static void brandAndModel(ListingFilter filter, Set<ListingFacetGroup> excluded, StringBuilder sql,
                                      Map<String, Object> parameters) {
        if (excluded.contains(ListingFacetGroup.BRAND)
                || (!filter.hasBrandOrModel() && !filter.hasCatalogMakeOrModel())) {
            return;
        }
        List<String> alternatives = new ArrayList<>();
        if (excluded.contains(ListingFacetGroup.MODEL)) {
            List<String> selected = filter.selectedBrands();
            if (!selected.isEmpty()) {
                alternatives.add("lower(l.brand) IN (:selectedBrands)");
                parameters.put("selectedBrands", selected);
            }
            List<String> selectedMakes = filter.selectedMakeCodes();
            if (!selectedMakes.isEmpty()) {
                alternatives.add(MAKE_KEY + " IN (:selectedMakeCodes)");
                parameters.put("selectedMakeCodes", selectedMakes);
            }
        } else {
            // Catalog codes (add-catalogo-vehiculos, design D6): the code of the listing, or the slug of its text.
            if (!filter.makeCodes().isEmpty()) {
                alternatives.add(MAKE_KEY + " IN (:makeCodes)");
                parameters.put("makeCodes", filter.makeCodes());
            }
            if (!filter.modelCodes().isEmpty()) {
                alternatives.add(MODEL_KEY + " IN (:modelCodes)");
                parameters.put("modelCodes", filter.modelCodes());
            }
            if (!filter.brands().isEmpty()) {
                alternatives.add("lower(l.brand) IN (:brands)");
                parameters.put("brands", filter.brands());
            }
            if (!filter.brandModels().isEmpty()) {
                alternatives.add("(lower(l.brand) || ':' || lower(l.model)) IN (:brandModels)");
                parameters.put("brandModels", filter.brandModels());
            }
            if (!filter.looseModels().isEmpty()) {
                alternatives.add("lower(l.model) IN (:looseModels)");
                parameters.put("looseModels", filter.looseModels());
            }
        }
        if (alternatives.isEmpty()) {
            return;
        }
        if (filter.hasCatalogMakeOrModel()) {
            parameters.put("slugFrom", SLUG_FROM);
            parameters.put("slugTo", SLUG_TO);
        }
        sql.append(" AND (").append(String.join(" OR ", alternatives)).append(')');
    }

    private static void in(Collection<? extends Enum<?>> values, Set<ListingFacetGroup> excluded,
                           ListingFacetGroup group, String fragment, String parameter, StringBuilder sql,
                           Map<String, Object> parameters) {
        if (values.isEmpty() || excluded.contains(group)) {
            return;
        }
        sql.append(fragment);
        parameters.put(parameter, values.stream().map(Enum::name).toList());
    }

    private static void bound(Object value, String fragment, String parameter, StringBuilder sql,
                                Map<String, Object> parameters) {
        if (value == null) {
            return;
        }
        sql.append(fragment);
        parameters.put(parameter, value);
    }

    private static void flag(boolean active, Set<ListingFacetGroup> excluded, ListingFacetGroup group, String fragment,
                             StringBuilder sql) {
        if (active && !excluded.contains(group)) {
            sql.append(fragment);
        }
    }

    /** JSON array of catalog codes (enum names: letters, digits and underscores only, never request text). */
    static String jsonArray(List<String> codes) {
        StringBuilder json = new StringBuilder("[");
        for (int index = 0; index < codes.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            json.append('"').append(codes.get(index)).append('"');
        }
        return json.append(']').toString();
    }
}
