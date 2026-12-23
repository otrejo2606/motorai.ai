package ai.motoria.postgres;

import ai.motoria.bluebook.service.BluebookSnapshotService;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.exchangerate.service.ExchangeRateService;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.domain.PriceRange;
import ai.motoria.listing.dto.ListingSearchRequest;
import ai.motoria.listing.repository.ListingRepository;
import ai.motoria.listing.repository.ListingSearchSql;
import ai.motoria.listing.service.ListingPriceNormalizer;
import ai.motoria.listing.service.ListingSearchParser;
import ai.motoria.media.domain.MediaKind;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.repository.MediaObjectRepository;
import ai.motoria.payment.repository.ChargeRepository;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.service.HealthyMileageService;
import io.quarkus.test.TestTransaction;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The queries that broke (or could break) only in the demo, with rows, against the real PostgreSQL (audit finding 9):
 * the public search with its orders and price range (finding 5), the agenda of the services, the refunds, the daily
 * snapshot of the price guide, the healthy mileage of the vehicle report, the clean-up of the service photos and the
 * columns of V116 and V119. Every test runs in a transaction that is rolled back: the database stays as Flyway left it.
 */
@QuarkusTest
@TestProfile(PostgresIt.Profile.class)
@Tag(PostgresIt.TAG)
class RiskyQueriesPostgresTest {

    @Inject
    EntityManager entityManager;

    @Inject
    ListingRepository listingRepository;

    @Inject
    ListingPriceNormalizer priceNormalizer;

    @Inject
    ExchangeRateService exchangeRateService;

    @Inject
    ServiceBookingRepository bookingRepository;

    @Inject
    ChargeRepository chargeRepository;

    @Inject
    MediaObjectRepository mediaObjectRepository;

    @Inject
    BluebookSnapshotService bluebookSnapshotService;

    @Inject
    HealthyMileageService healthyMileageService;

    // ---------- Search: price by value (finding 5, V122) ----------

    @Test
    @TestTransaction
    void theSearchOrdersAndFiltersThePriceByValueWhateverTheCurrency() {
        String brand = "itbrand" + UUID.randomUUID().toString().substring(0, 8);
        try {
            rate(LocalDate.now(ZoneId.of("America/Costa_Rica")), "500");
            UUID colones = listing(brand, "Uno", 2020, "9000000", "CRC", "PUBLISHED", 50000, false);
            UUID cheapDollars = listing(brand, "Dos", 2020, "10000", "USD", "PUBLISHED", 60000, false);
            UUID dearDollars = listing(brand, "Tres", 2020, "25000", "USD", "PUBLISHED", 70000, false);
            UUID hidden = listing(brand, "Cuatro", 2020, "1000", "USD", "PUBLISHED", 80000, true);
            UUID sold = listing(brand, "Cinco", 2020, "20000", "USD", "SOLD", 90000, false);

            // Rows loaded by SQL (the seeds of the demo) have no normalized price: the refresh fills them.
            assertTrue(priceNormalizer.refresh() >= 4);
            assertEquals(0, new BigDecimal("12500000").compareTo(decimal("price_crc", dearDollars)));
            assertEquals(0, new BigDecimal("18000").compareTo(decimal("price_usd", colones)));
            assertEquals(0, priceNormalizer.refresh(), "nothing to write without a new rate");

            ListingFilter all = filter(brand, null, null, null);
            assertEquals(List.of(cheapDollars, colones, dearDollars, hidden),
                    listingRepository.searchIds(all, ListingSort.PRICE_ASC, 0, 10),
                    "$10 000 (5 M) < 9 M colones < $25 000 (12,5 M); «precio a consultar» last");
            assertEquals(List.of(dearDollars, colones, cheapDollars, hidden),
                    listingRepository.searchIds(all, ListingSort.PRICE_DESC, 0, 10));

            ListingFilter upTo20000Dollars = filter(brand, "USD", null, "20000");
            assertEquals(Set.of(cheapDollars, colones),
                    Set.copyOf(listingRepository.searchIds(upTo20000Dollars, ListingSort.NEWEST, 0, 10)),
                    "a range in dollars also finds the listing in colones worth $18 000");
            assertEquals(2, listingRepository.countMatching(upTo20000Dollars));
            ListingFilter from6Millions = filter(brand, "CRC", "6000000", null);
            assertEquals(Set.of(colones, dearDollars),
                    Set.copyOf(listingRepository.searchIds(from6Millions, ListingSort.NEWEST, 0, 10)),
                    "a range in colones also finds the listing in dollars worth 12,5 M");

            List<Object[]> stats = listingRepository.facetRows(ListingSearchSql.priceStats(all));
            assertEquals(2, stats.size());
            assertEquals("CRC", stats.get(0)[0]);
            assertEquals(0, new BigDecimal("5000000").compareTo((BigDecimal) stats.get(0)[1]));
            assertEquals(0, new BigDecimal("12500000").compareTo((BigDecimal) stats.get(0)[2]));
            assertEquals(3L, ((Number) stats.get(0)[3]).longValue(), "the hidden price is not in the slider");
            assertEquals("USD", stats.get(1)[0]);
            assertEquals(0, new BigDecimal("10000").compareTo((BigDecimal) stats.get(1)[1]));
            assertEquals(0, new BigDecimal("25000").compareTo((BigDecimal) stats.get(1)[2]));

            // Every order and every facet of the search runs with rows.
            for (ListingSort sort : ListingSort.values()) {
                assertEquals(4, listingRepository.searchIds(all, sort, 0, 10).size(), sort.name());
            }

            // A new daily rate: the listings on sale follow it, the sold one keeps the rate of its time.
            rate(LocalDate.now(ZoneId.of("America/Costa_Rica")), "600");
            assertEquals(4, priceNormalizer.refresh());
            assertEquals(0, new BigDecimal("15000000").compareTo(decimal("price_crc", dearDollars)));
            assertEquals(0, new BigDecimal("15000").compareTo(decimal("price_usd", colones)));
            assertEquals(0, new BigDecimal("10000000").compareTo(decimal("price_crc", sold)));
            assertEquals(0, new BigDecimal("500").compareTo(decimal("price_fx_rate", sold)));
            assertEquals(0, new BigDecimal("25000").compareTo(decimal("price", dearDollars)), "the published price");
        } finally {
            // The rate of this transaction must not stay in the cache of the application.
            exchangeRateService.invalidate();
        }
    }

    @Test
    @TestTransaction
    void aListingSavedThroughTheEntityKeepsItsNormalizedPrice() {
        try {
            rate(LocalDate.now(ZoneId.of("America/Costa_Rica")), "500");
            Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "it",
                    "it", new BigDecimal("30000"), "USD", 10000);
            listing.applyRecommendedPriceRange(new PriceRange(new BigDecimal("28000"), new BigDecimal("32000")));
            priceNormalizer.normalize(listing);
            listingRepository.persistAndFlush(listing);
            entityManager.clear();

            Listing read = listingRepository.findById(listing.getId());
            assertEquals(0, new BigDecimal("15000000").compareTo(read.getPriceCrc()));
            assertEquals(0, new BigDecimal("30000").compareTo(read.getPriceUsd()));
            assertEquals(0, new BigDecimal("500").compareTo(read.getPriceFxRate()));
            assertTrue(read.getPublicCode().startsWith("MOT-"), "the code comes from the sequence of the database");
        } finally {
            exchangeRateService.invalidate();
        }
    }

    // ---------- Services: agenda by interval ----------

    @Test
    @TestTransaction
    void theAgendaFindsTheBookingsThatOverlapAnInterval() {
        UUID partner = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant ten = now.plus(1, ChronoUnit.DAYS);
        UUID confirmed = booking(partner, ten, ten.plus(2, ChronoUnit.HOURS), "CONFIRMED", null);
        UUID held = booking(partner, ten.plus(3, ChronoUnit.HOURS), ten.plus(4, ChronoUnit.HOURS), "PENDING_PAYMENT",
                now.plus(10, ChronoUnit.MINUTES));
        booking(partner, ten.plus(3, ChronoUnit.HOURS), ten.plus(4, ChronoUnit.HOURS), "PENDING_PAYMENT",
                now.minus(1, ChronoUnit.MINUTES));
        booking(partner, ten, ten.plus(2, ChronoUnit.HOURS), "CANCELLED", null);
        booking(UUID.randomUUID(), ten, ten.plus(2, ChronoUnit.HOURS), "CONFIRMED", null);

        assertEquals(Set.of(confirmed), ids(bookingRepository.activeOverlapping(partner,
                ten.plus(1, ChronoUnit.HOURS), ten.plus(90, ChronoUnit.MINUTES), now)), "inside a longer booking");
        assertEquals(Set.of(confirmed), ids(bookingRepository.activeOverlapping(partner,
                ten.minus(1, ChronoUnit.HOURS), ten.plus(1, ChronoUnit.HOURS), now)), "overlaps its start");
        assertEquals(Set.of(), ids(bookingRepository.activeOverlapping(partner,
                ten.plus(2, ChronoUnit.HOURS), ten.plus(3, ChronoUnit.HOURS), now)), "back to back is free");
        assertEquals(Set.of(held), ids(bookingRepository.activeOverlapping(partner,
                ten.plus(3, ChronoUnit.HOURS), ten.plus(5, ChronoUnit.HOURS), now)),
                "a payment in course holds the bay; an expired hold does not");
        assertEquals(Set.of(confirmed, held), ids(bookingRepository.activeOverlapping(partner, ten.minus(1,
                ChronoUnit.DAYS), ten.plus(1, ChronoUnit.DAYS), now)));

        // V116: the columns of the audit of the services, read through the entity.
        entityManager.clear();
        ServiceBooking read = bookingRepository.findById(confirmed);
        assertFalse(read.isSizeDeclaredByCustomer());
        assertEquals(0, BigDecimal.ZERO.compareTo(read.getPackDiscountLost()));
        assertEquals(null, read.getRefundAmount());
        assertEquals(1, bookingRepository.ofPartners(List.of(partner), ten.minus(1, ChronoUnit.HOURS),
                ten.plus(150, ChronoUnit.MINUTES)).size());
        assertNotNull(bookingRepository.ratings(List.of(partner)));
    }

    // ---------- V119: discount of a pack in the orders ----------

    @Test
    @TestTransaction
    void theOrdersCarryTheColumnsOfThePackDiscount() {
        @SuppressWarnings("unchecked")
        List<Object[]> columns = entityManager.createNativeQuery("SELECT column_name, is_nullable, column_default"
                + " FROM information_schema.columns WHERE table_schema = 'parts' AND table_name = 'purchase_order'"
                + " AND column_name IN ('refund_amount', 'pack_discount_lost', 'pack_discount_forfeited')"
                + " ORDER BY column_name").getResultList();
        assertEquals(3, columns.size());
        assertEquals("pack_discount_forfeited", columns.get(0)[0]);
        assertEquals("NO", columns.get(0)[1]);
        assertEquals("0", columns.get(0)[2]);
        assertEquals("NO", columns.get(1)[1]);
        assertEquals("YES", columns.get(2)[1]);
        assertEquals(1L, ((Number) entityManager.createNativeQuery("SELECT count(*) FROM pg_constraint"
                + " WHERE conname = 'purchase_order_pack_discount_ck'").getSingleResult()).longValue());

        UUID store = UUID.randomUUID();
        entityManager.createNativeQuery("INSERT INTO parts.store (id, name, legal_name, legal_id, kind, province,"
                + " canton, address, phone, email, status, applicant_id, created_at, created_by, updated_at,"
                + " updated_by) VALUES (:id, 'it', 'it', :legalId, 'MIXED', 'SAN_JOSE', 'it', 'it', '22220000',"
                + " 'it@example.invalid', 'ACTIVE', gen_random_uuid(), now(), 'it', now(), 'it')")
                .setParameter("id", store).setParameter("legalId", "IT" + Long.toString(System.nanoTime(), 36))
                .executeUpdate();
        String order = "INSERT INTO parts.purchase_order (id, code, store_id, buyer_id, status, payment_mode, delivery,"
                + " preferred_date, products_total, services_total, shipping_total, total, pack_discount_lost,"
                + " created_at, created_by, updated_at, updated_by) VALUES (gen_random_uuid(), :code, :store,"
                + " gen_random_uuid(), 'CONFIRMED', 'IN_STORE', 'PICKUP', CURRENT_DATE, 1000, 0, 0, 1000, :lost, now(),"
                + " 'it', now(), 'it')";
        assertEquals(1, entityManager.createNativeQuery(order).setParameter("code", "IT" + UUID.randomUUID().toString().substring(0, 8))
                .setParameter("store", store).setParameter("lost", 100).executeUpdate());
        assertThrows(PersistenceException.class, () -> entityManager.createNativeQuery(order)
                .setParameter("code", "IT" + UUID.randomUUID().toString().substring(0, 8)).setParameter("store", store)
                .setParameter("lost", -1).executeUpdate(), "purchase_order_pack_discount_ck");
    }

    // ---------- Payments: refunds due ----------

    @Test
    @TestTransaction
    void theRefundsDueComeOldestFirstAndStopAtTheLimitOfAttempts() {
        Instant now = Instant.now();
        UUID never = charge("REFUND_PENDING", 0, null);
        UUID due = charge("REFUND_PENDING", 2, now.minus(5, ChronoUnit.MINUTES));
        UUID waiting = charge("REFUND_PENDING", 1, now.plus(5, ChronoUnit.MINUTES));
        UUID exhausted = charge("REFUND_PENDING", 5, now.minus(1, ChronoUnit.HOURS));
        UUID paid = charge("PAID", 0, null);

        List<UUID> ids = chargeRepository.refundPendingIds(now, 5, 500);
        assertTrue(ids.indexOf(never) >= 0 && ids.indexOf(due) > ids.indexOf(never), "never tried first: " + ids);
        assertFalse(ids.contains(waiting));
        assertFalse(ids.contains(exhausted));
        assertFalse(ids.contains(paid));
        assertTrue(chargeRepository.lock(due).isPresent(), "SELECT ... FOR UPDATE on the real table");
        assertNotNull(chargeRepository.page(null, 0, 5).list());
        assertNotNull(chargeRepository.closedIdsForReconciliation(List.of("sandbox"), now.minus(1, ChronoUnit.DAYS),
                now, 10));
    }

    // ---------- Media: clean-up of the service photos (POST /backoffice/media/service-photos/sanitize) ----------

    @Test
    @TestTransaction
    void thePhotosStillToSanitizeAreTheOnesWithoutTheMark() {
        long before = mediaObjectRepository.countNotSanitized(MediaKind.SERVICE_PHOTO);
        UUID original = media("SERVICE_PHOTO", "CONFIRMED", null);
        UUID otherMetadata = media("SERVICE_PHOTO", "CONFIRMED", "{\"width\":800}");
        UUID sanitized = media("SERVICE_PHOTO", "CONFIRMED", "{\"sanitized\":true,\"width\":800}");
        UUID failed = media("SERVICE_PHOTO", "CONFIRMED", "{\"sanitizeFailed\":true}");
        UUID pendingUpload = media("SERVICE_PHOTO", "PENDING_UPLOAD", null);

        Set<UUID> pending = Set.copyOf(mediaObjectRepository.listNotSanitized(MediaKind.SERVICE_PHOTO, 500).stream()
                .map(MediaObject::getId).toList());
        assertTrue(pending.containsAll(Set.of(original, otherMetadata)), "null metadata is still to sanitize");
        assertFalse(pending.contains(sanitized));
        assertFalse(pending.contains(failed), "a photo that already failed is not tried on every run");
        assertFalse(pending.contains(pendingUpload));
        assertEquals(before + 3, mediaObjectRepository.countNotSanitized(MediaKind.SERVICE_PHOTO),
                "the count of what is left includes the ones that failed");
    }

    // ---------- Price guide: daily snapshot ----------

    @Test
    @TestTransaction
    void theDailySnapshotOfThePriceGuideIsTakenTwiceWithoutDuplicates() {
        String brand = "Itguia" + UUID.randomUUID().toString().substring(0, 6);
        for (int index = 0; index < 6; index++) {
            listing(brand, "Modelo", 2019, String.valueOf(8000000 + index * 100000), "CRC", "PUBLISHED",
                    60000 + index * 1000, false);
        }
        listing(brand, "Modelo", 2019, "16000", "USD", "PUBLISHED", 65000, false);
        LocalDate day = LocalDate.now(ZoneId.of("America/Costa_Rica"));

        BluebookSnapshotService.Outcome first = bluebookSnapshotService.take(day, BluebookSnapshotService.TRIGGER_MANUAL,
                true);
        assertTrue(first.taken());
        assertTrue(first.listings() >= 7, "listings read: " + first.listings());
        assertTrue(first.priceChanges() >= 7, "first row of the price trajectory of each listing");
        long groups = count("SELECT count(*) FROM bluebook.market_snapshot WHERE brand = :value", brand);
        assertTrue(groups >= 1, "the year group and the model group");

        BluebookSnapshotService.Outcome second = bluebookSnapshotService.take(day,
                BluebookSnapshotService.TRIGGER_MANUAL, true);
        assertTrue(second.taken());
        assertEquals(0, second.priceChanges(), "no price changed: the trajectory gets no new row");
        assertEquals(groups, count("SELECT count(*) FROM bluebook.market_snapshot WHERE brand = :value", brand));
        assertFalse(bluebookSnapshotService.take(day, BluebookSnapshotService.TRIGGER_SCHEDULE, false).taken(),
                "the day already has its snapshot");
    }

    // ---------- Vehicle report: healthy mileage from the listings ----------

    @Test
    @TestTransaction
    void theHealthyMileageOfTheVehicleReportReadsTheListings() {
        String brand = "Itinforme" + UUID.randomUUID().toString().substring(0, 6);
        for (int index = 0; index < 8; index++) {
            listing(brand, "Modelo", 2018, "9000000", "CRC", "PUBLISHED", 80000 + index * 5000, false);
        }
        VehicleReportViews.HealthyMileageView view = healthyMileageService.assess(new HealthyMileageService.Subject(
                "CAR", "SUV", brand, "Modelo", 2018, 90000, "LISTING_DECLARED", Instant.now()));
        assertNotNull(view);
        assertNotNull(view.classification(), "a vehicle with year and km always gets its classification");
    }

    // ---------- Rows ----------

    private ListingFilter filter(String brand, String currency, String minPrice, String maxPrice) {
        ListingSearchRequest request = new ListingSearchRequest();
        request.brand = List.of(brand);
        request.currency = currency;
        request.minPrice = minPrice;
        request.maxPrice = maxPrice;
        return ListingSearchParser.parse(request, "CRC");
    }

    private UUID listing(String brand, String model, int year, String price, String currency, String status,
                         int mileage, boolean priceOnRequest) {
        UUID id = UUID.randomUUID();
        boolean sold = "SOLD".equals(status);
        entityManager.createNativeQuery("INSERT INTO listing.listing (id, title, description, status, category,"
                        + " seller_id, price, price_min, price_max, mileage, created_at, updated_at, vehicle_id,"
                        + " country_code, currency, trust_level, negotiable, created_by, updated_by, brand, model,"
                        + " model_year, body_type, published_at, sold_at, price_on_request, price_crc, price_usd,"
                        + " price_fx_rate) VALUES (:id, :title, 'it', :status, 'CAR', gen_random_uuid(), :price, 0, 0,"
                        + " :mileage, now(), now(), gen_random_uuid(), 'CR', :currency, 'NONE', false, 'it', 'it',"
                        + " :brand, :model, :year, 'SUV', now(), " + (sold ? "now()" : "NULL") + ", :onRequest, "
                        // The sold one was normalized with the rate of its time (500).
                        + (sold ? ":price * 500, :price, 500" : "NULL, NULL, NULL") + ")")
                .setParameter("id", id).setParameter("title", brand + " " + model).setParameter("status", status)
                .setParameter("price", new BigDecimal(price)).setParameter("mileage", mileage)
                .setParameter("currency", currency).setParameter("brand", brand).setParameter("model", model)
                .setParameter("year", year).setParameter("onRequest", priceOnRequest).executeUpdate();
        return id;
    }

    private void rate(LocalDate day, String colonesPerDollar) {
        BigDecimal value = new BigDecimal(colonesPerDollar);
        entityManager.createNativeQuery("INSERT INTO fx.daily_rate (rate_date, buy_rate, sell_rate, source, loaded_at,"
                        + " created_at, created_by, updated_at, updated_by) VALUES (:day, :rate, :rate, 'MANUAL', now(),"
                        + " now(), 'it', now(), 'it') ON CONFLICT (rate_date) DO UPDATE SET buy_rate = EXCLUDED.buy_rate,"
                        + " sell_rate = EXCLUDED.sell_rate")
                .setParameter("day", day).setParameter("rate", value).executeUpdate();
        entityManager.createNativeQuery("DELETE FROM fx.daily_rate WHERE rate_date > :day").setParameter("day", day)
                .executeUpdate();
        // The rates already read in this transaction are entities of its persistence context: without this the
        // service would see the old value (in the application every read has its own transaction).
        entityManager.flush();
        entityManager.clear();
        exchangeRateService.invalidate();
    }

    private UUID booking(UUID partner, Instant startsAt, Instant endsAt, String status, Instant holdUntil) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery("INSERT INTO servicios.booking (id, code, service_id, partner_id, customer_id,"
                        + " category, service_title, vehicle_size, starts_at, ends_at, mobile, price, surcharge,"
                        + " discount, total, commission_pct, commission_gross, commission, partner_payout, currency,"
                        + " status, hold_until, with_products, refund_requested, version, created_at, created_by,"
                        + " updated_at, updated_by) VALUES (:id, :code, gen_random_uuid(), :partner,"
                        + " gen_random_uuid(), 'DETAILING', 'it', 'SUV', :startsAt, :endsAt, false, 10000, 0, 0, 10000,"
                        + " 10, 1000, 1000, 9000, 'CRC', :status, :holdUntil, false, false, 0, now(), 'it', now(),"
                        + " 'it')")
                .setParameter("id", id).setParameter("code", "IT" + Long.toString(System.nanoTime(), 36))
                .setParameter("partner", partner).setParameter("startsAt", startsAt).setParameter("endsAt", endsAt)
                .setParameter("status", status)
                .setParameter("holdUntil", new org.hibernate.query.TypedParameterValue<>(
                        org.hibernate.type.StandardBasicTypes.INSTANT, holdUntil))
                .executeUpdate();
        return id;
    }

    private UUID charge(String status, int attempts, Instant nextAttemptAt) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery("INSERT INTO payment.charge (id, purpose, reference_id, payer_id, amount,"
                        + " currency, description, status, provider, expires_at, paid_at, refund_reason, refund_seq,"
                        + " refund_attempts, refund_next_attempt_at, created_at, created_by, updated_at, updated_by)"
                        + " VALUES (:id, 'INSPECTION', gen_random_uuid(), gen_random_uuid(), 15000, 'CRC', 'it',"
                        + " :status, 'sandbox', now(), now(), 'it', 1, :attempts, :nextAttemptAt, now(), 'it', now(),"
                        + " 'it')")
                .setParameter("id", id).setParameter("status", status).setParameter("attempts", attempts)
                .setParameter("nextAttemptAt", new org.hibernate.query.TypedParameterValue<>(
                        org.hibernate.type.StandardBasicTypes.INSTANT, nextAttemptAt))
                .executeUpdate();
        return id;
    }

    private UUID media(String kind, String status, String captureMetadata) {
        UUID id = UUID.randomUUID();
        entityManager.createNativeQuery("INSERT INTO media.media_object (id, owner_id, kind, storage_key, content_type,"
                        + " declared_size, visibility, status, confirmed_at, capture_metadata, created_at, created_by,"
                        + " updated_at, updated_by) VALUES (:id, gen_random_uuid(), :kind, :key, 'image/jpeg', 1000,"
                        + " 'PRIVATE', :status, now(), :metadata, now(), 'it', now(), 'it')")
                .setParameter("id", id).setParameter("kind", kind).setParameter("key", "it/" + id)
                .setParameter("status", status)
                .setParameter("metadata", new org.hibernate.query.TypedParameterValue<>(
                        org.hibernate.type.StandardBasicTypes.STRING, captureMetadata))
                .executeUpdate();
        return id;
    }

    private BigDecimal decimal(String column, UUID listingId) {
        // The column is one of the constants of this test, never a value.
        return (BigDecimal) entityManager.createNativeQuery("SELECT " + column + " FROM listing.listing WHERE id = :id")
                .setParameter("id", listingId).getSingleResult();
    }

    private long count(String sql, String value) {
        return ((Number) entityManager.createNativeQuery(sql).setParameter("value", value).getSingleResult())
                .longValue();
    }

    private static Set<UUID> ids(List<ServiceBooking> bookings) {
        return Set.copyOf(bookings.stream().map(ServiceBooking::getId).toList());
    }
}
