package ai.motoria.postgres;

import ai.motoria.listing.repository.ListingRepository;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import org.hibernate.query.TypedParameterValue;
import org.hibernate.type.StandardBasicTypes;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-disponibilidad-publica-precio-tarjeta, against the real PostgreSQL with V125: the listings the refresh job reads
 * (only PUBLISHED ones whose verdict is missing or due, by id after the cursor) and the bulk update of the verdict,
 * written only while the listing keeps the price and the currency it was computed with. Every test runs in a
 * transaction that is rolled back; other rows of the database may exist, so the assertions look only at the rows of the
 * test.
 */
@QuarkusTest
@TestProfile(PostgresIt.Profile.class)
@Tag(PostgresIt.TAG)
class FairPriceVerdictPostgresTest {

    private static final String INSERT_LISTING = """
            INSERT INTO listing.listing (id, title, description, status, category, seller_id, price, price_min,
                price_max, mileage, created_at, updated_at, vehicle_id, country_code, currency, trust_level, negotiable,
                created_by, updated_by, brand, model, model_year, body_type, published_at, price_on_request,
                fair_price_checked_at)
            VALUES (:id, 'it fair price', 'it', :status, 'CAR', gen_random_uuid(), :price, 0, 0, 50000, now(), now(),
                gen_random_uuid(), 'CR', :currency, 'NONE', false, 'it', 'it', 'Toyota', 'Corolla', 2020, 'SEDAN',
                now(), :onRequest, :checkedAt)""";

    private static final String SELECT_VERDICT = """
            SELECT fair_price_position, fair_price_checked_at FROM listing.listing WHERE id = :id""";

    @Inject
    EntityManager entityManager;

    @Inject
    ListingRepository listingRepository;

    @Test
    @TestTransaction
    void onlyThePublishedListingsWithAMissingOrDueVerdictAreRead() {
        Instant now = Instant.now();
        Instant cutoff = now.minus(Duration.ofHours(24));
        UUID dueOld = listing("PUBLISHED", "9000000", "CRC", now.minus(Duration.ofHours(30)));
        UUID dueNever = listing("PUBLISHED", "9500000", "CRC", null);
        UUID recent = listing("PUBLISHED", "9800000", "CRC", now.minus(Duration.ofHours(2)));
        // EXPIRED and not PAUSED: listing_paused_ck (V62) needs paused_at, which this insert does not write.
        UUID expired = listing("EXPIRED", "9900000", "CRC", null);
        UUID onRequest = listing("PUBLISHED", "45000000", "CRC", null, true);

        List<UUID> due = listingRepository.listFairPriceDue(cutoff, null, 500);

        assertTrue(due.contains(dueOld), "published with a verdict of 30 h");
        assertTrue(due.contains(dueNever), "published without a verdict");
        assertFalse(due.contains(recent), "published with a verdict of 2 h");
        assertFalse(due.contains(expired), "not published, even without a verdict");
        assertFalse(due.contains(onRequest), "«Precio a consultar»: never computed, so it would be due forever");
    }

    @Test
    @TestTransaction
    void theCursorReadsOnlyTheIdsAfterIt() {
        Instant cutoff = Instant.now().minus(Duration.ofHours(24));
        UUID one = listing("PUBLISHED", "9000000", "CRC", null);
        UUID two = listing("PUBLISHED", "9100000", "CRC", null);
        // The order is the one of PostgreSQL for uuid (not UUID.compareTo of Java): taken from the query itself.
        List<UUID> mine = listingRepository.listFairPriceDue(cutoff, null, 500).stream()
                .filter(id -> id.equals(one) || id.equals(two))
                .toList();
        assertEquals(2, mine.size());
        UUID first = mine.get(0);
        UUID second = mine.get(1);

        List<UUID> after = listingRepository.listFairPriceDue(cutoff, first, 500);

        assertFalse(after.contains(first), "the cursor itself is not read again");
        assertTrue(after.contains(second), "the next id is read");
        List<UUID> before = listingRepository.listFairPriceDue(cutoff, second, 500);
        assertFalse(before.contains(first), "an id before the cursor is not read");
    }

    @Test
    @TestTransaction
    void theVerdictIsWrittenOnlyWhileThePriceAndTheCurrencyAreTheSame() {
        UUID id = listing("PUBLISHED", "9000000", "CRC", null);
        Instant checkedAt = Instant.now();

        assertEquals(1, listingRepository.updateFairPrice(id, "WITHIN", checkedAt, new BigDecimal("9000000.00"),
                "CRC"));
        Object[] written = verdict(id);
        assertEquals("WITHIN", written[0]);
        assertTrue(written[1] != null, "the date of the computation is stored");

        assertEquals(0, listingRepository.updateFairPrice(id, "BELOW", checkedAt, new BigDecimal("9500000"), "CRC"),
                "computed with another price");
        assertEquals(0, listingRepository.updateFairPrice(id, "BELOW", checkedAt, new BigDecimal("9000000"), "USD"),
                "computed with another currency");
        assertEquals("WITHIN", verdict(id)[0]);

        assertEquals(1, listingRepository.updateFairPrice(id, null, checkedAt, new BigDecimal("9000000"), "CRC"),
                "low confidence: no position, but the date");
        assertNull(verdict(id)[0]);
    }

    private UUID listing(String status, String price, String currency, Instant checkedAt) {
        return listing(status, price, currency, checkedAt, false);
    }

    private UUID listing(String status, String price, String currency, Instant checkedAt, boolean priceOnRequest) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery(INSERT_LISTING)
                .setParameter("id", id)
                .setParameter("status", status)
                .setParameter("price", new BigDecimal(price))
                .setParameter("currency", currency)
                .setParameter("onRequest", priceOnRequest)
                .setParameter("checkedAt", new TypedParameterValue<>(StandardBasicTypes.INSTANT, checkedAt))
                .executeUpdate();
        return id;
    }

    private Object[] verdict(UUID id) {
        return (Object[]) entityManager.createNativeQuery(SELECT_VERDICT).setParameter("id", id).getSingleResult();
    }
}
