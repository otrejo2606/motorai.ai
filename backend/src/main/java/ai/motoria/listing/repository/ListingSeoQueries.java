package ai.motoria.listing.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only queries of the pages for search engines (add-seo-portal): published listings grouped by the same make and
 * model keys the public search filters by ({@link ListingSearchSql#MAKE_KEY} and {@link ListingSearchSql#MODEL_KEY}),
 * so that a landing page and the search it links to always show the same cars.
 */
@ApplicationScoped
public class ListingSeoQueries {

    @Inject
    EntityManager entityManager;

    /** make key, model key, most frequent brand, most frequent model, count. */
    public record ModelRow(String makeKey, String modelKey, String brand, String model, long listings) {
    }

    public record KeyRow(UUID id, String makeKey, String modelKey) {
    }

    public record SitemapRow(UUID id, Instant updatedAt) {
    }

    public List<ModelRow> modelCounts() {
        Query query = entityManager.createNativeQuery("SELECT " + ListingSearchSql.MAKE_KEY + ", "
                + ListingSearchSql.MODEL_KEY + ", mode() WITHIN GROUP (ORDER BY l.brand),"
                + " mode() WITHIN GROUP (ORDER BY l.model), count(*)"
                + ListingSearchSql.FROM_PUBLISHED
                + " AND coalesce(btrim(l.brand), '') <> '' AND coalesce(btrim(l.model), '') <> ''"
                + " GROUP BY 1, 2 ORDER BY 5 DESC, 3, 4");
        slugParameters(query);
        List<ModelRow> rows = new ArrayList<>();
        for (Object row : query.getResultList()) {
            Object[] values = (Object[]) row;
            rows.add(new ModelRow((String) values[0], (String) values[1], (String) values[2], (String) values[3],
                    ((Number) values[4]).longValue()));
        }
        return rows;
    }

    public Map<String, Long> provinceCounts() {
        List<?> result = entityManager.createNativeQuery("SELECT l.province, count(*)" + ListingSearchSql.FROM_PUBLISHED
                + " AND l.province IS NOT NULL GROUP BY 1").getResultList();
        Map<String, Long> counts = new HashMap<>();
        for (Object row : result) {
            Object[] values = (Object[]) row;
            counts.put((String) values[0], ((Number) values[1]).longValue());
        }
        return counts;
    }

    /** Published ids, newest first; every filter is optional. */
    public List<UUID> publishedIds(String makeKey, String modelKey, String province, int limit) {
        StringBuilder sql = new StringBuilder("SELECT l.id").append(ListingSearchSql.FROM_PUBLISHED);
        Map<String, Object> parameters = new HashMap<>();
        boolean slug = false;
        if (makeKey != null) {
            sql.append(" AND ").append(ListingSearchSql.MAKE_KEY).append(" = :makeKey");
            parameters.put("makeKey", makeKey);
            slug = true;
        }
        if (modelKey != null) {
            sql.append(" AND ").append(ListingSearchSql.MODEL_KEY).append(" = :modelKey");
            parameters.put("modelKey", modelKey);
            slug = true;
        }
        if (province != null) {
            sql.append(" AND l.province = :province");
            parameters.put("province", province);
        }
        sql.append(" ORDER BY l.published_at DESC NULLS LAST, l.id");
        Query query = entityManager.createNativeQuery(sql.toString());
        parameters.forEach(query::setParameter);
        if (slug) {
            slugParameters(query);
        }
        List<UUID> ids = new ArrayList<>();
        for (Object value : query.setMaxResults(limit).getResultList()) {
            ids.add(value instanceof UUID uuid ? uuid : UUID.fromString(value.toString()));
        }
        return ids;
    }

    /** Published listings of the given categories, newest first (add-motos-cuadraciclos). */
    public List<UUID> publishedIdsInCategories(List<String> categories, int limit) {
        Query query = entityManager.createNativeQuery("SELECT l.id" + ListingSearchSql.FROM_PUBLISHED
                + " AND l.category IN (:categories) ORDER BY l.published_at DESC NULLS LAST, l.id");
        query.setParameter("categories", categories);
        List<UUID> ids = new ArrayList<>();
        for (Object value : query.setMaxResults(limit).getResultList()) {
            ids.add(value instanceof UUID uuid ? uuid : UUID.fromString(value.toString()));
        }
        return ids;
    }

    public List<KeyRow> keys(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Query query = entityManager.createNativeQuery("SELECT l.id, " + ListingSearchSql.MAKE_KEY + ", "
                + ListingSearchSql.MODEL_KEY + " FROM listing.listing l WHERE l.id IN (:ids)");
        query.setParameter("ids", ids);
        slugParameters(query);
        List<KeyRow> rows = new ArrayList<>();
        for (Object row : query.getResultList()) {
            Object[] values = (Object[]) row;
            UUID id = values[0] instanceof UUID uuid ? uuid : UUID.fromString(values[0].toString());
            rows.add(new KeyRow(id, (String) values[1], (String) values[2]));
        }
        return rows;
    }

    public List<SitemapRow> sitemap(int limit) {
        List<?> result = entityManager.createNativeQuery("SELECT l.id, l.updated_at" + ListingSearchSql.FROM_PUBLISHED
                + " ORDER BY l.updated_at DESC, l.id").setMaxResults(limit).getResultList();
        List<SitemapRow> rows = new ArrayList<>();
        for (Object row : result) {
            Object[] values = (Object[]) row;
            UUID id = values[0] instanceof UUID uuid ? uuid : UUID.fromString(values[0].toString());
            rows.add(new SitemapRow(id, instant(values[1])));
        }
        return rows;
    }

    private static Instant instant(Object value) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toInstant();
        }
        if (value instanceof OffsetDateTime offset) {
            return offset.toInstant();
        }
        return null;
    }

    private static void slugParameters(Query query) {
        query.setParameter("slugFrom", ListingSearchSql.SLUG_FROM);
        query.setParameter("slugTo", ListingSearchSql.SLUG_TO);
    }
}
