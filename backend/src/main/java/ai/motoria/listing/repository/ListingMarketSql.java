package ai.motoria.listing.repository;

import ai.motoria.common.port.MarketQuery;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SQL of the market reads of add-comparador-precio (design D2 and D4). Pure, like {@link ListingSearchSql}: the text is
 * assembled only from the fixed fragments of this class and every value travels as a named parameter. Each status is a
 * separate statement with its literal in the WHERE, so the partial indexes {@code WHERE status = 'PUBLISHED'} of V13
 * (brand and model, price) and {@code WHERE status = 'SOLD'} of V40 are implied by the query.
 */
public final class ListingMarketSql {

    static final String SELECT_PUBLISHED = "SELECT l.id FROM listing.listing l WHERE l.status = 'PUBLISHED'";
    static final String SELECT_SOLD = "SELECT l.id FROM listing.listing l WHERE l.status = 'SOLD'";
    static final String ORDER_BY = " ORDER BY l.published_at DESC NULLS LAST, l.id";

    static final String COUNTRY = " AND l.country_code = :country";
    static final String CURRENCY = " AND l.currency = :currency";
    static final String EXCLUDE = " AND l.id <> :excludeId";
    static final String BRAND = " AND lower(l.brand) = :brand";
    static final String MODEL = " AND lower(l.model) = :model";
    static final String MODEL_CODE = " AND l.catalog_model_code = :modelCode";
    static final String MODEL_CODE_OR_TEXT = " AND (l.catalog_model_code = :modelCode OR (l.catalog_model_code IS NULL"
            + " AND lower(l.brand) = :brand AND lower(l.model) = :model))";
    static final String CATEGORY = " AND l.category = :category";
    static final String BODY_TYPES = " AND l.body_type IN (:bodyTypes)";
    static final String FUELS = " AND l.fuel IN (:fuels)";
    static final String TRANSMISSIONS = " AND l.transmission IN (:transmissions)";
    /** «Precio a consultar»: a hidden price never answers a price range (it would reveal it). */
    static final String MIN_PRICE = " AND l.price >= :minPrice AND NOT l.price_on_request";
    static final String MAX_PRICE = " AND l.price <= :maxPrice AND NOT l.price_on_request";
    static final String YEAR_FROM = " AND l.model_year >= :yearFrom";
    static final String YEAR_TO = " AND l.model_year <= :yearTo";
    static final String MIN_MILEAGE = " AND l.mileage >= :minMileage";
    static final String MAX_MILEAGE = " AND l.mileage <= :maxMileage";
    static final String PUBLISHED_WITHIN =
            " AND l.published_at >= CURRENT_TIMESTAMP - make_interval(days => :publishedWithinDays)";

    private ListingMarketSql() {
    }

    public static ListingSearchSql.Statement published(MarketQuery query) {
        return statement(SELECT_PUBLISHED, query);
    }

    public static ListingSearchSql.Statement sold(MarketQuery query) {
        return statement(SELECT_SOLD, query);
    }

    static ListingSearchSql.Statement statement(String select, MarketQuery query) {
        StringBuilder sql = new StringBuilder(select);
        Map<String, Object> parameters = new HashMap<>();
        value(query.countryCode(), COUNTRY, "country", sql, parameters);
        value(query.currency(), CURRENCY, "currency", sql, parameters);
        value(query.excludeId(), EXCLUDE, "excludeId", sql, parameters);
        String brand = lower(query.brand());
        String model = lower(query.model());
        if (query.catalogModelCode() == null) {
            value(brand, BRAND, "brand", sql, parameters);
            value(model, MODEL, "model", sql, parameters);
        } else if (brand != null && model != null) {
            // add-catalogo-vehiculos (design D7): the code, or the text for listings that are not matched yet.
            sql.append(MODEL_CODE_OR_TEXT);
            parameters.put("modelCode", query.catalogModelCode());
            parameters.put("brand", brand);
            parameters.put("model", model);
        } else {
            sql.append(MODEL_CODE);
            parameters.put("modelCode", query.catalogModelCode());
        }
        value(query.category(), CATEGORY, "category", sql, parameters);
        values(query.bodyTypes(), BODY_TYPES, "bodyTypes", sql, parameters);
        values(query.fuels(), FUELS, "fuels", sql, parameters);
        values(query.transmissions(), TRANSMISSIONS, "transmissions", sql, parameters);
        value(query.minPrice(), MIN_PRICE, "minPrice", sql, parameters);
        value(query.maxPrice(), MAX_PRICE, "maxPrice", sql, parameters);
        value(query.yearFrom(), YEAR_FROM, "yearFrom", sql, parameters);
        value(query.yearTo(), YEAR_TO, "yearTo", sql, parameters);
        value(query.minMileage(), MIN_MILEAGE, "minMileage", sql, parameters);
        value(query.maxMileage(), MAX_MILEAGE, "maxMileage", sql, parameters);
        value(query.publishedWithinDays(), PUBLISHED_WITHIN, "publishedWithinDays", sql, parameters);
        sql.append(ORDER_BY);
        return new ListingSearchSql.Statement(sql.toString(), parameters);
    }

    private static void value(Object value, String fragment, String parameter, StringBuilder sql,
                              Map<String, Object> parameters) {
        if (value == null) {
            return;
        }
        sql.append(fragment);
        parameters.put(parameter, value);
    }

    private static void values(List<String> values, String fragment, String parameter, StringBuilder sql,
                               Map<String, Object> parameters) {
        if (values == null || values.isEmpty()) {
            return;
        }
        sql.append(fragment);
        parameters.put(parameter, List.copyOf(values));
    }

    static String lower(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
