package ai.motoria.bluebook.repository;

import ai.motoria.bluebook.domain.MarketSnapshot;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static ai.motoria.common.persistence.NativeRows.decimal;
import static ai.motoria.common.persistence.NativeRows.integer;
import static ai.motoria.common.persistence.NativeRows.localDate;
import static ai.motoria.common.persistence.NativeRows.text;

/**
 * Persistence of the daily market snapshots (add-bluebook): fixed SQL with named parameters over the
 * {@code bluebook} schema. The caller owns the transaction.
 */
@ApplicationScoped
public class MarketSnapshotRepository {

    static final String COLUMNS = "s.country_code, s.snapshot_date, s.make_key, s.model_key, s.brand, s.model,"
            + " s.model_year, s.category, s.active_count, s.priced_count, s.price_median, s.price_avg, s.price_p10,"
            + " s.price_p90, s.mileage_median, s.usd_count, s.fx_rate, s.period_days, s.sold_count,"
            + " s.closing_price_median, s.days_listed_median, s.demo";

    /** Last run of a country. */
    public record Run(LocalDate snapshotDate, String trigger, int groups, int listings, int sold, int priceChanges,
                      BigDecimal fxRate, Instant finishedAt) {
    }

    @Inject
    EntityManager entityManager;

    /** Serializes the snapshot of a country and day across instances until the transaction ends. */
    public void lock(String countryCode, LocalDate day) {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(:lockKey))")
                .setParameter("lockKey", "bluebook-snapshot:" + countryCode + ":" + day).getSingleResult();
    }

    public boolean runExists(String countryCode, LocalDate day) {
        return !entityManager.createNativeQuery("SELECT 1 FROM bluebook.snapshot_run r"
                        + " WHERE r.country_code = :country AND r.snapshot_date = :day")
                .setParameter("country", countryCode).setParameter("day", day).getResultList().isEmpty();
    }

    public int deleteDay(String countryCode, LocalDate day) {
        return entityManager.createNativeQuery("DELETE FROM bluebook.market_snapshot"
                        + " WHERE country_code = :country AND snapshot_date = :day")
                .setParameter("country", countryCode).setParameter("day", day).executeUpdate();
    }

    public void insert(MarketSnapshot snapshot) {
        entityManager.createNativeQuery("""
                        INSERT INTO bluebook.market_snapshot (id, country_code, snapshot_date, make_key, model_key, brand,
                            model, model_year, category, active_count, priced_count, price_median, price_avg, price_p10,
                            price_p90, mileage_median, usd_count, fx_rate, period_days, sold_count, closing_price_median,
                            days_listed_median, demo, created_at)
                        VALUES (:id, :country, :day, :makeKey, :modelKey, :brand, :model, :modelYear, :category,
                            :activeCount, :pricedCount, CAST(:median AS numeric), CAST(:average AS numeric),
                            CAST(:p10 AS numeric), CAST(:p90 AS numeric), CAST(:mileage AS integer), :usdCount,
                            CAST(:fxRate AS numeric), :periodDays, :soldCount, CAST(:closing AS numeric),
                            CAST(:daysListed AS integer), :demo, now())""")
                .setParameter("id", UUID.randomUUID())
                .setParameter("country", snapshot.countryCode())
                .setParameter("day", snapshot.snapshotDate())
                .setParameter("makeKey", snapshot.makeKey())
                .setParameter("modelKey", snapshot.modelKey())
                .setParameter("brand", snapshot.brand())
                .setParameter("model", snapshot.model())
                .setParameter("modelYear", snapshot.modelYear())
                .setParameter("category", snapshot.category())
                .setParameter("activeCount", snapshot.activeCount())
                .setParameter("pricedCount", snapshot.pricedCount())
                .setParameter("median", plain(snapshot.priceMedian()))
                .setParameter("average", plain(snapshot.priceAverage()))
                .setParameter("p10", plain(snapshot.priceP10()))
                .setParameter("p90", plain(snapshot.priceP90()))
                .setParameter("mileage", plain(snapshot.mileageMedian()))
                .setParameter("usdCount", snapshot.usdCount())
                .setParameter("fxRate", plain(snapshot.fxRate()))
                .setParameter("periodDays", snapshot.periodDays())
                .setParameter("soldCount", snapshot.soldCount())
                .setParameter("closing", plain(snapshot.closingPriceMedian()))
                .setParameter("daysListed", plain(snapshot.daysListedMedian()))
                .setParameter("demo", snapshot.demo())
                .executeUpdate();
    }

    public void saveRun(String countryCode, LocalDate day, String trigger, int groups, int listings, int sold,
                        int priceChanges, BigDecimal fxRate) {
        entityManager.createNativeQuery("""
                        INSERT INTO bluebook.snapshot_run (country_code, snapshot_date, run_trigger, group_count,
                            listing_count, sold_count, price_changes, fx_rate, finished_at)
                        VALUES (:country, :day, :trigger, :groups, :listings, :sold, :priceChanges,
                            CAST(:fxRate AS numeric), now())
                        ON CONFLICT (country_code, snapshot_date) DO UPDATE SET run_trigger = EXCLUDED.run_trigger,
                            group_count = EXCLUDED.group_count, listing_count = EXCLUDED.listing_count,
                            sold_count = EXCLUDED.sold_count, price_changes = EXCLUDED.price_changes,
                            fx_rate = EXCLUDED.fx_rate, finished_at = EXCLUDED.finished_at""")
                .setParameter("country", countryCode).setParameter("day", day).setParameter("trigger", trigger)
                .setParameter("groups", groups).setParameter("listings", listings).setParameter("sold", sold)
                .setParameter("priceChanges", priceChanges).setParameter("fxRate", plain(fxRate)).executeUpdate();
    }

    public Optional<Run> lastRun(String countryCode) {
        List<?> rows = entityManager.createNativeQuery("SELECT r.snapshot_date, r.run_trigger, r.group_count,"
                        + " r.listing_count, r.sold_count, r.price_changes, r.fx_rate, r.finished_at"
                        + " FROM bluebook.snapshot_run r WHERE r.country_code = :country"
                        + " ORDER BY r.snapshot_date DESC")
                .setParameter("country", countryCode).setMaxResults(1).getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = (Object[]) rows.get(0);
        return Optional.of(new Run(localDate(row[0]), text(row[1]), integer(row[2]), integer(row[3]), integer(row[4]),
                integer(row[5]), decimal(row[6]), instant(row[7])));
    }

    /** Day of the most recent snapshot rows of a country (demo rows count); empty when there are none. */
    public Optional<LocalDate> latestDay(String countryCode) {
        Object day = entityManager.createNativeQuery("SELECT max(s.snapshot_date) FROM bluebook.market_snapshot s"
                + " WHERE s.country_code = :country").setParameter("country", countryCode).getSingleResult();
        return Optional.ofNullable(localDate(day));
    }

    /** Every group of a day, biggest first. */
    public List<MarketSnapshot> ofDay(String countryCode, LocalDate day) {
        return map(entityManager.createNativeQuery("SELECT " + COLUMNS + " FROM bluebook.market_snapshot s"
                        + " WHERE s.country_code = :country AND s.snapshot_date = :day"
                        + " ORDER BY s.active_count DESC, s.make_key, s.model_key, s.model_year")
                .setParameter("country", countryCode).setParameter("day", day));
    }

    /** History of one group between two days, oldest first. */
    public List<MarketSnapshot> series(String countryCode, String makeKey, String modelKey, int modelYear,
                                       String category, LocalDate from, LocalDate to) {
        return map(entityManager.createNativeQuery("SELECT " + COLUMNS + " FROM bluebook.market_snapshot s"
                        + " WHERE s.country_code = :country AND s.make_key = :makeKey AND s.model_key = :modelKey"
                        + " AND s.model_year = :modelYear AND s.category = :category"
                        + " AND s.snapshot_date BETWEEN :dayFrom AND :dayTo ORDER BY s.snapshot_date")
                .setParameter("country", countryCode).setParameter("makeKey", makeKey)
                .setParameter("modelKey", modelKey).setParameter("modelYear", modelYear)
                .setParameter("category", category).setParameter("dayFrom", from).setParameter("dayTo", to));
    }

    private static List<MarketSnapshot> map(Query query) {
        List<MarketSnapshot> snapshots = new ArrayList<>();
        for (Object row : query.getResultList()) {
            Object[] v = (Object[]) row;
            snapshots.add(new MarketSnapshot(text(v[0]), localDate(v[1]), text(v[2]), text(v[3]), text(v[4]),
                    text(v[5]), integer(v[6]), text(v[7]), integer(v[8]), integer(v[9]), decimal(v[10]),
                    decimal(v[11]), decimal(v[12]), decimal(v[13]), integer(v[14]), integer(v[15]), decimal(v[16]),
                    integer(v[17]), integer(v[18]), decimal(v[19]), integer(v[20]), Boolean.TRUE.equals(v[21])));
        }
        return snapshots;
    }

    /** Nullable numbers travel as text and are cast in SQL: a null parameter has no type for the driver. */
    private static String plain(Number value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal.toPlainString() : value.toString();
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
}
