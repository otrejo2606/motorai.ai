package ai.motoria.listing.repository;

import ai.motoria.common.port.ListingBluebookPort.Observation;
import ai.motoria.common.port.ListingBluebookPort.Sale;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.integer;
import static ai.motoria.common.persistence.NativeRows.text;

/**
 * Queries of the price guide (add-bluebook): fixed SQL with named parameters. The make and model keys are the ones of
 * the public search ({@link ListingSearchSql#MAKE_KEY}, {@link ListingSearchSql#MODEL_KEY}), so the guide, the landing
 * pages and the search always group the same cars. No id, plate nor seller is ever selected.
 */
@ApplicationScoped
public class ListingBluebookQueries {

    /** Used listings whose price is public and positive. */
    static final String ELIGIBLE = " AND l.country_code = :country AND l.stock = 'USED' AND l.price_on_request = false"
            + " AND l.price > 0 AND l.currency IS NOT NULL"
            + " AND coalesce(btrim(l.brand), '') <> '' AND coalesce(btrim(l.model), '') <> ''";

    static final String COLUMNS = "SELECT " + ListingSearchSql.MAKE_KEY + ", " + ListingSearchSql.MODEL_KEY
            + ", btrim(l.brand), btrim(l.model), l.model_year, l.category, l.price, l.currency, l.mileage";

    static final String PUBLISHED = COLUMNS + ListingSearchSql.FROM_PUBLISHED + ELIGIBLE;

    static final String SOLD = COLUMNS + ", CASE WHEN l.published_at IS NULL OR l.sold_at < l.published_at THEN NULL"
            + " ELSE floor(extract(epoch FROM (l.sold_at - l.published_at)) / 86400)::int END"
            + " FROM listing.listing l WHERE l.status = 'SOLD' AND l.sold_at >= :soldFrom AND l.sold_at < :soldTo"
            + ELIGIBLE;

    /**
     * One row for each listing whose price, currency or status differs from its last row. The first row of a listing
     * that was already sold carries the day of the sale (it is its final price); any other row carries the day of the
     * run. Running it twice the same day writes nothing new.
     */
    static final String RECORD_TRAJECTORY = """
            INSERT INTO listing.listing_price_history (id, listing_id, observed_on, price, currency, status, created_at)
            SELECT gen_random_uuid(), l.id,
                   CASE WHEN last.price IS NULL AND l.status = 'SOLD' AND l.sold_at IS NOT NULL
                        THEN least(CAST(:day AS date), (l.sold_at AT TIME ZONE 'America/Costa_Rica')::date)
                        ELSE CAST(:day AS date) END,
                   l.price, l.currency, l.status, now()
            FROM listing.listing l
            LEFT JOIN LATERAL (
                SELECT h.price, h.currency, h.status
                FROM listing.listing_price_history h
                WHERE h.listing_id = l.id
                ORDER BY h.observed_on DESC
                LIMIT 1
            ) last ON true
            WHERE l.country_code = :country AND l.status IN ('PUBLISHED', 'PAUSED', 'SOLD') AND l.price > 0
              AND l.currency IS NOT NULL
              AND (last.price IS NULL OR last.price <> l.price OR last.currency <> l.currency OR last.status <> l.status)
            ON CONFLICT (listing_id, observed_on)
            DO UPDATE SET price = EXCLUDED.price, currency = EXCLUDED.currency, status = EXCLUDED.status""";

    @Inject
    EntityManager entityManager;

    public List<Observation> published(String countryCode, String makeKey, String modelKey) {
        StringBuilder sql = new StringBuilder(PUBLISHED);
        if (makeKey != null) {
            sql.append(" AND ").append(ListingSearchSql.MAKE_KEY).append(" = :makeKey");
        }
        if (modelKey != null) {
            sql.append(" AND ").append(ListingSearchSql.MODEL_KEY).append(" = :modelKey");
        }
        Query query = slug(entityManager.createNativeQuery(sql.toString())).setParameter("country", countryCode);
        if (makeKey != null) {
            query.setParameter("makeKey", makeKey);
        }
        if (modelKey != null) {
            query.setParameter("modelKey", modelKey);
        }
        List<Observation> observations = new ArrayList<>();
        for (Object row : query.getResultList()) {
            Object[] values = (Object[]) row;
            observations.add(new Observation(text(values[0]), text(values[1]), text(values[2]), text(values[3]),
                    integer(values[4]), text(values[5]), decimal(values[6]), text(values[7]), integer(values[8])));
        }
        return observations;
    }

    public List<Sale> soldBetween(String countryCode, Instant from, Instant to) {
        Query query = slug(entityManager.createNativeQuery(SOLD)).setParameter("country", countryCode)
                .setParameter("soldFrom", from).setParameter("soldTo", to);
        List<Sale> sales = new ArrayList<>();
        for (Object row : query.getResultList()) {
            Object[] values = (Object[]) row;
            sales.add(new Sale(text(values[0]), text(values[1]), text(values[2]), text(values[3]), integer(values[4]),
                    text(values[5]), decimal(values[6]), text(values[7]), integer(values[9])));
        }
        return sales;
    }

    public int recordPriceTrajectory(String countryCode, LocalDate day) {
        return entityManager.createNativeQuery(RECORD_TRAJECTORY).setParameter("country", countryCode)
                .setParameter("day", day).executeUpdate();
    }

    private static Query slug(Query query) {
        return query.setParameter("slugFrom", ListingSearchSql.SLUG_FROM).setParameter("slugTo", ListingSearchSql.SLUG_TO);
    }
}
