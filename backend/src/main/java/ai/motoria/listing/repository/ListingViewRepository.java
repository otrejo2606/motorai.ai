package ai.motoria.listing.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Daily views of a listing (add-captacion-mercado D3): one row per listing and day, upserted.
 */
@ApplicationScoped
public class ListingViewRepository {

    @Inject
    EntityManager entityManager;

    public void increment(UUID listingId, LocalDate day) {
        entityManager.createNativeQuery("""
                        INSERT INTO listing.listing_view_daily (listing_id, day, views) VALUES (:listing, :day, 1)
                        ON CONFLICT (listing_id, day) DO UPDATE SET views = listing.listing_view_daily.views + 1""")
                .setParameter("listing", listingId)
                .setParameter("day", day)
                .executeUpdate();
    }

    /**
     * One exit click of a contact button (add-plan-maestro-comercial D3); {@code column} is a fixed column name chosen
     * by {@link ai.motoria.listing.domain.ContactChannel}, never client input.
     */
    public void incrementClick(UUID listingId, LocalDate day, String column) {
        entityManager.createNativeQuery("INSERT INTO listing.listing_view_daily (listing_id, day, views, " + column
                        + ") VALUES (:listing, :day, 0, 1) ON CONFLICT (listing_id, day) DO UPDATE SET " + column
                        + " = listing.listing_view_daily." + column + " + 1")
                .setParameter("listing", listingId)
                .setParameter("day", day)
                .executeUpdate();
    }

    /** Exit clicks from {@code from} (inclusive): {seller WhatsApp, verification}. */
    public long[] clicks(UUID listingId, LocalDate from) {
        Object[] row = (Object[]) entityManager.createNativeQuery("""
                        SELECT coalesce(sum(seller_whatsapp_clicks), 0), coalesce(sum(verify_clicks), 0)
                        FROM listing.listing_view_daily WHERE listing_id = :listing AND day >= :from""")
                .setParameter("listing", listingId)
                .setParameter("from", from)
                .getSingleResult();
        return new long[]{((Number) row[0]).longValue(), ((Number) row[1]).longValue()};
    }

    /** Views per day from {@code from} (inclusive); days without views are absent. */
    @SuppressWarnings("unchecked")
    public Map<LocalDate, Integer> daily(UUID listingId, LocalDate from) {
        List<Object[]> rows = entityManager.createNativeQuery("""
                        SELECT day, views FROM listing.listing_view_daily
                        WHERE listing_id = :listing AND day >= :from ORDER BY day""")
                .setParameter("listing", listingId)
                .setParameter("from", from)
                .getResultList();
        Map<LocalDate, Integer> result = new LinkedHashMap<>();
        for (Object[] row : rows) {
            LocalDate day = row[0] instanceof java.sql.Date date ? date.toLocalDate() : (LocalDate) row[0];
            result.put(day, ((Number) row[1]).intValue());
        }
        return result;
    }

    public long total(UUID listingId) {
        return ((Number) entityManager.createNativeQuery(
                        "SELECT coalesce(sum(views), 0) FROM listing.listing_view_daily WHERE listing_id = :listing")
                .setParameter("listing", listingId)
                .getSingleResult()).longValue();
    }

    /**
     * Average views in the period of the other published listings of the same brand and model (or of the same
     * category when there are fewer than {@code minPeers}).
     *
     * @return {average, peers}; average is null without peers
     */
    public Object[] peerAverage(UUID listingId, String brand, String model, String category, LocalDate from,
                                int minPeers) {
        Object[] byModel = peerAverageWhere(listingId, from,
                "lower(l.brand) = lower(:brand) AND lower(l.model) = lower(:model)", brand, model, null);
        if (byModel[1] != null && ((Number) byModel[1]).intValue() >= minPeers) {
            return byModel;
        }
        return peerAverageWhere(listingId, from, "l.category = :category", null, null, category);
    }

    private Object[] peerAverageWhere(UUID listingId, LocalDate from, String condition, String brand, String model,
                                      String category) {
        var query = entityManager.createNativeQuery("""
                SELECT avg(coalesce(v.total, 0)), count(*) FROM listing.listing l
                LEFT JOIN (SELECT listing_id, sum(views) AS total FROM listing.listing_view_daily
                           WHERE day >= :from GROUP BY listing_id) v ON v.listing_id = l.id
                WHERE l.status = 'PUBLISHED' AND l.id <> :listing""" + " AND " + condition);
        query.setParameter("from", from).setParameter("listing", listingId);
        if (brand != null) {
            query.setParameter("brand", brand).setParameter("model", model == null ? "" : model);
        }
        if (category != null) {
            query.setParameter("category", category);
        }
        Object[] row = (Object[]) query.getSingleResult();
        long peers = ((Number) row[1]).longValue();
        return new Object[]{peers == 0 || row[0] == null ? null : ((Number) row[0]).doubleValue(), peers};
    }
}
