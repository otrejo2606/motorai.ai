package ai.motoria.listing.repository;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.RegistryCheckStatus;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Persistence only. Queries are built from fixed fragments with named parameters (no user text in the query). The
 * public search and its facets (add-busqueda-dinamica) run the native statements of {@link ListingSearchSql}.
 */
@ApplicationScoped
public class ListingRepository implements PanacheRepositoryBase<Listing, UUID> {

    private static final List<ListingStatus> ACTIVE_STATUSES =
            List.of(ListingStatus.DRAFT, ListingStatus.PENDING_REVIEW, ListingStatus.PUBLISHED, ListingStatus.PAUSED);

    /**
     * Ids of the published listings that match, in the requested order, for one page (pages from 0).
     */
    public List<UUID> searchIds(ListingFilter filter, ListingSort sort, int page, int size) {
        Query query = nativeQuery(ListingSearchSql.searchIds(filter, sort));
        query.setFirstResult(page * size);
        query.setMaxResults(size);
        return rows(query).stream().map(ListingRepository::toUuid).toList();
    }

    public long countMatching(ListingFilter filter) {
        return toLong(nativeQuery(ListingSearchSql.count(filter)).getSingleResult());
    }

    /**
     * Ids of a market read of add-comparador-precio ({@link ListingMarketSql}), at most {@code limit}.
     */
    public List<UUID> marketIds(ListingSearchSql.Statement statement, int limit) {
        Query query = nativeQuery(statement);
        query.setMaxResults(limit);
        return rows(query).stream().map(ListingRepository::toUuid).toList();
    }

    /**
     * Ids of published listings featured now (add-promocion-redes), in random order so that every paid placement gets
     * its share of the strip.
     */
    @SuppressWarnings("unchecked")
    public List<UUID> featuredIds(Instant now, int limit) {
        Query query = getEntityManager().createNativeQuery(
                "SELECT id FROM listing.listing WHERE status = 'PUBLISHED' AND featured_until > :now ORDER BY random()");
        query.setParameter("now", now);
        query.setMaxResults(limit);
        return ((List<Object>) query.getResultList()).stream().map(ListingRepository::toUuid).toList();
    }

    /**
     * Listings with these ids, in the order of {@code ids} (the photos are loaded in batches by the entity mapping).
     */
    public List<Listing> findByIds(List<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<UUID, Integer> position = new HashMap<>();
        for (int index = 0; index < ids.size(); index++) {
            position.put(ids.get(index), index);
        }
        return list("id in ?1", ids).stream()
                .sorted(Comparator.comparingInt(listing -> position.getOrDefault(listing.getId(), Integer.MAX_VALUE)))
                .toList();
    }

    /** Rows of a facet statement (several columns per row). */
    public List<Object[]> facetRows(ListingSearchSql.Statement statement) {
        return rows(nativeQuery(statement)).stream()
                .map(row -> row instanceof Object[] columns ? columns : new Object[] {row})
                .toList();
    }

    /** The single row of an aggregate statement without GROUP BY. */
    public Object[] singleRow(ListingSearchSql.Statement statement) {
        Object row = nativeQuery(statement).getSingleResult();
        return row instanceof Object[] columns ? columns : new Object[] {row};
    }

    public PanacheQuery<Listing> findBySeller(UUID sellerId, int page, int size) {
        return find("sellerId", Sort.descending("updatedAt"), sellerId).page(page, size);
    }

    public PanacheQuery<Listing> findByStatus(ListingStatus status, int page, int size) {
        return find("status", Sort.ascending("updatedAt"), status).page(page, size);
    }

    public List<Listing> listActiveBySellerAndVehicle(UUID sellerId, UUID vehicleId) {
        return list("sellerId = ?1 and vehicleId = ?2 and status in ?3", sellerId, vehicleId, ACTIVE_STATUSES);
    }

    /** Listings of the seller for the vehicle past the draft: sent to review, published, paused or sold. */
    public long countBeyondDraftBySellerAndVehicle(UUID sellerId, UUID vehicleId) {
        return count("sellerId = ?1 and vehicleId = ?2 and status in ?3", sellerId, vehicleId, Listing.BEYOND_DRAFT);
    }

    public List<Listing> listActiveByVehicle(UUID vehicleId) {
        return list("vehicleId = ?1 and status in ?2", vehicleId, ACTIVE_STATUSES);
    }

    /**
     * Listings whose paid registry check is pending (add-publicacion-pagada), oldest first; a listing tried after
     * {@code triedBefore} waits for its next turn.
     */
    public List<Listing> pendingRegistryChecks(Instant triedBefore, int limit) {
        return find("registryCheckStatus = ?1 and (registryCheckedAt is null or registryCheckedAt < ?2)",
                Sort.ascending("updatedAt"), RegistryCheckStatus.PENDING, triedBefore).page(0, limit).list();
    }

    /**
     * Active listings without the plate digit, by id after {@code afterId} (null for the first page): the backfill of
     * V13 (add-busqueda-dinamica, design D6).
     */
    public List<Listing> listWithoutPlateDigit(UUID afterId, int limit) {
        if (afterId == null) {
            return find("plateLastDigit is null and status in ?1", Sort.ascending("id"), ACTIVE_STATUSES)
                    .page(0, limit).list();
        }
        return find("plateLastDigit is null and status in ?1 and id > ?2", Sort.ascending("id"), ACTIVE_STATUSES, afterId)
                .page(0, limit).list();
    }

    /**
     * Writes the derived plate digit without touching the audit columns: it is not an edit of the seller.
     */
    public int updatePlateDigit(UUID listingId, Integer digit) {
        return update("plateLastDigit = ?1 where id = ?2", digit, listingId);
    }

    /**
     * Listings without a catalog model code, by id after {@code afterId} (null for the first page): the matching job of
     * add-catalogo-vehiculos (design D4), served by {@code ix_listing_catalog_unmatched} (V41).
     */
    public List<Listing> listWithoutCatalog(UUID afterId, int limit) {
        if (afterId == null) {
            return find("catalogModelCode is null", Sort.ascending("id")).page(0, limit).list();
        }
        return find("catalogModelCode is null and id > ?1", Sort.ascending("id"), afterId).page(0, limit).list();
    }

    /**
     * Writes the derived catalog codes without touching the audit columns: it is not an edit of the seller.
     */
    public int updateCatalogCodes(UUID listingId, String makeCode, String modelCode, String versionCode) {
        return update("catalogMakeCode = ?1, catalogModelCode = ?2, catalogVersionCode = ?3 where id = ?4", makeCode,
                modelCode, versionCode, listingId);
    }

    // The literal PUBLISHED (not a parameter) lets PostgreSQL match the partial index WHERE status = 'PUBLISHED'.
    static final String FAIR_PRICE_DUE = """
            select l.id from Listing l
            where l.status = ai.motoria.common.domain.ListingStatus.PUBLISHED
              and l.priceOnRequest = false and l.price is not null and l.currency is not null
              and (l.fairPriceCheckedAt is null or l.fairPriceCheckedAt < :before)
            order by l.id""";
    static final String FAIR_PRICE_DUE_AFTER = """
            select l.id from Listing l
            where l.status = ai.motoria.common.domain.ListingStatus.PUBLISHED
              and l.priceOnRequest = false and l.price is not null and l.currency is not null
              and (l.fairPriceCheckedAt is null or l.fairPriceCheckedAt < :before)
              and l.id > :after
            order by l.id""";

    /**
     * Ids of the PUBLISHED listings with a public price (not «Precio a consultar», price and currency present) whose
     * fair price verdict is missing or older than {@code checkedBefore}, by id after
     * {@code afterId} (null for the first page): the refresh job of add-disponibilidad-publica-precio-tarjeta, served
     * by {@code ix_listing_published_fair_price_checked} (V125).
     */
    public List<UUID> listFairPriceDue(Instant checkedBefore, UUID afterId, int limit) {
        var query = getEntityManager()
                .createQuery(afterId == null ? FAIR_PRICE_DUE : FAIR_PRICE_DUE_AFTER, UUID.class)
                .setParameter("before", checkedBefore);
        if (afterId != null) {
            query.setParameter("after", afterId);
        }
        return query.setMaxResults(limit).getResultList();
    }

    /**
     * Writes the derived fair price verdict without touching the audit columns (it is not an edit of the seller), only
     * while the listing keeps the price and the currency it was computed with.
     *
     * @return rows written (0 when the price changed meanwhile or the listing does not exist)
     */
    public int updateFairPrice(UUID listingId, String position, Instant checkedAt, BigDecimal price, String currency) {
        return update("fairPricePosition = ?1, fairPriceCheckedAt = ?2 where id = ?3 and price = ?4 and currency = ?5",
                position, checkedAt, listingId, price, currency);
    }

    /**
     * Audit finding 5 (V122): price in colones and in dollars of every listing still on sale, with the rate in force.
     * Only the rows whose values differ are written, so a run without a new rate writes nothing; rows that never had
     * the columns (loaded by SQL) are filled whatever their status. Derived data: the audit columns are not touched.
     *
     * @return rows written
     */
    public int normalizePrices(BigDecimal colonesPerDollar) {
        return getEntityManager().createNativeQuery(NORMALIZE_PRICES)
                .setParameter("rate", colonesPerDollar)
                .executeUpdate();
    }

    static final String PRICE_CRC = "CASE l.currency WHEN 'CRC' THEN l.price ELSE round(l.price * :rate, 2) END";
    static final String PRICE_USD = "CASE l.currency WHEN 'USD' THEN l.price ELSE round(l.price / :rate, 2) END";

    static final String NORMALIZE_PRICES = "UPDATE listing.listing l SET price_crc = " + PRICE_CRC + ", price_usd = "
            + PRICE_USD + ", price_fx_rate = :rate"
            + " WHERE l.price IS NOT NULL AND l.currency IN ('CRC', 'USD')"
            + " AND (l.price_crc IS NULL OR l.price_usd IS NULL"
            + " OR (l.status IN ('DRAFT', 'PENDING_REVIEW', 'PUBLISHED', 'PAUSED')"
            + " AND (l.price_crc <> " + PRICE_CRC + " OR l.price_usd <> " + PRICE_USD + ")))";

    private Query nativeQuery(ListingSearchSql.Statement statement) {
        // The SQL text only has the fixed fragments of ListingSearchSql; request values travel as named parameters.
        // nosemgrep: java.lang.security.audit.formatted-sql-string.formatted-sql-string
        Query query = getEntityManager().createNativeQuery(statement.sql());
        for (Map.Entry<String, Object> parameter : statement.parameters().entrySet()) {
            query.setParameter(parameter.getKey(), parameter.getValue());
        }
        return query;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> rows(Query query) {
        return query.getResultList();
    }

    private static UUID toUuid(Object value) {
        return value instanceof UUID uuid ? uuid : UUID.fromString(String.valueOf(value));
    }

    static long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    // ---------- add-captacion-mercado ----------

    /** The seller had published another listing before (the welcome placement is only for the first one). */
    public boolean sellerPublishedBefore(UUID sellerId, UUID exceptListingId) {
        return count("sellerId = ?1 and id <> ?2 and publishedAt is not null", sellerId, exceptListingId) > 0;
    }

    /**
     * Published listings whose availability cycle started before {@code cycleBefore} and that were not reminded
     * after {@code remindedBefore}: they get the next "¿sigue disponible?" reminder (D1).
     */
    public List<UUID> dueForAvailabilityReminder(Instant cycleBefore, Instant remindedBefore, int maxReminders, int limit) {
        return getEntityManager().createQuery("""
                        select l.id from Listing l
                        where l.status = ai.motoria.common.domain.ListingStatus.PUBLISHED
                          and coalesce(l.availabilityConfirmedAt, l.publishedAt) < :cycleBefore
                          and l.availabilityReminders < :max
                          and (l.availabilityRemindedAt is null or l.availabilityRemindedAt < :remindedBefore)
                        order by l.publishedAt""", UUID.class)
                .setParameter("cycleBefore", cycleBefore)
                .setParameter("remindedBefore", remindedBefore)
                .setParameter("max", maxReminders)
                .setMaxResults(limit)
                .getResultList();
    }

    /** Published listings that used every reminder and stayed silent for the gap after the last one (D1). */
    public List<UUID> dueForPause(Instant remindedBefore, int maxReminders, int limit) {
        return getEntityManager().createQuery("""
                        select l.id from Listing l
                        where l.status = ai.motoria.common.domain.ListingStatus.PUBLISHED
                          and l.availabilityReminders >= :max
                          and l.availabilityRemindedAt < :remindedBefore
                        order by l.availabilityRemindedAt""", UUID.class)
                .setParameter("remindedBefore", remindedBefore)
                .setParameter("max", maxReminders)
                .setMaxResults(limit)
                .getResultList();
    }

    /**
     * Published listings with a certificate or with seal evidence, by id after {@code after} (add-sello-trust-verified).
     */
    public List<UUID> trustSealCandidates(UUID after, int limit) {
        String query = """
                select l.id from Listing l
                where l.status = ai.motoria.common.domain.ListingStatus.PUBLISHED
                  and (l.certificationId is not null or l.sealGrantedUntil is not null or l.sealEvaluatedAt is not null)
                """ + (after == null ? "" : " and l.id > :after") + " order by l.id";
        var typed = getEntityManager().createQuery(query, UUID.class);
        if (after != null) {
            typed.setParameter("after", after);
        }
        return typed.setMaxResults(limit).getResultList();
    }

    /** add-sello-trust-verified D7: listings with an open suspension of the seal, oldest suspension first. */
    public List<Listing> trustSealSuspended(int page, int size) {
        return getEntityManager().createQuery(
                        "select l from Listing l where l.sealSuspendedAt is not null order by l.sealSuspendedAt, l.id",
                        Listing.class)
                .setFirstResult(page * size).setMaxResults(size).getResultList();
    }

    public long countTrustSealSuspended() {
        return count("sealSuspendedAt is not null");
    }
}
