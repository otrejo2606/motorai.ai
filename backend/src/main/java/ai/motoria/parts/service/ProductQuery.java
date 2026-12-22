package ai.motoria.parts.service;

import ai.motoria.common.domain.TireSize;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * Filters of the product search (add-marketplace-accesorios). Inside a filter the values are alternatives (OR);
 * filters combine with AND. {@code category} includes its children; {@code size} only for tires; {@code carId} is a
 * car of the buyer's «Mi Garaje» (or {@code make}/{@code model}/{@code year} of a listing) and {@code compatibleOnly}
 * keeps the products that fit it. {@code deliveries}: INSTALL (installation at the store), PICKUP, SHIPPING.
 * {@code attributes}: values of the filterable attributes of the category, by key.
 */
public record ProductQuery(String category, String text, TireSize size, java.util.UUID carId, String make,
                           String model, Integer year, boolean compatibleOnly, Set<String> brands,
                           Set<String> conditions, Set<String> usages, Set<String> deliveries, Set<String> provinces,
                           boolean warranty, Map<String, Set<String>> attributes, BigDecimal priceMin,
                           BigDecimal priceMax, Sort sort, int page, int pageSize) {

    public enum Sort {
        RELEVANCE,
        SET_PRICE,
        PRICE,
        PRICE_DESC,
        DOT_YEAR,
        NEWEST
    }

    public enum Facet {
        CATEGORY,
        BRAND,
        CONDITION,
        USAGE,
        DELIVERY,
        PROVINCE,
        WARRANTY,
        COMPAT,
        ATTRIBUTE
    }

    public ProductQuery {
        brands = brands == null ? Set.of() : Set.copyOf(brands);
        conditions = conditions == null ? Set.of() : Set.copyOf(conditions);
        usages = usages == null ? Set.of() : Set.copyOf(usages);
        deliveries = deliveries == null ? Set.of() : Set.copyOf(deliveries);
        provinces = provinces == null ? Set.of() : Set.copyOf(provinces);
        attributes = attributes == null ? Map.of() : Map.copyOf(attributes);
        text = text == null || text.isBlank() ? null : text.strip();
        sort = sort == null ? Sort.RELEVANCE : sort;
        page = Math.max(0, page);
        pageSize = pageSize <= 0 ? 24 : Math.min(pageSize, 60);
    }
}
