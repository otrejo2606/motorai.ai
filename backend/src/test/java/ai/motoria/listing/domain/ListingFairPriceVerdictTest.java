package ai.motoria.listing.domain;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * add-disponibilidad-publica-precio-tarjeta: the fair price verdict of the card belongs to a price, so a change of the
 * price or the currency forgets it; an edit that keeps the price keeps it.
 */
class ListingFairPriceVerdictTest {

    private static final Instant CHECKED = Instant.parse("2026-12-28T10:00:00Z");

    private static Listing publishedWithVerdict() throws ReflectiveOperationException {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Title",
                "Description", BigDecimal.valueOf(10_000_000), "CRC", 50_000);
        listing.submitForReview();
        listing.publish();
        // The verdict is written by the ai module with a bulk update; the test puts it in the entity directly.
        set(listing, "fairPricePosition", "WITHIN");
        set(listing, "fairPriceCheckedAt", CHECKED);
        return listing;
    }

    private static void set(Listing listing, String name, Object value) throws ReflectiveOperationException {
        Field field = Listing.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(listing, value);
    }

    @Test
    void changingThePublishedPriceClearsTheVerdict() throws ReflectiveOperationException {
        Listing listing = publishedWithVerdict();
        listing.changePublishedPrice(BigDecimal.valueOf(9_500_000), Instant.now());
        assertNull(listing.getFairPricePosition());
        assertNull(listing.getFairPriceCheckedAt());
    }

    @Test
    void editingThePriceOrTheCurrencyClearsTheVerdict() throws ReflectiveOperationException {
        Listing otherPrice = publishedWithVerdict();
        otherPrice.updateDeclaredData("Title", "Description", BigDecimal.valueOf(11_000_000), "CRC", 50_000, null, null,
                null, false);
        assertNull(otherPrice.getFairPricePosition());
        assertNull(otherPrice.getFairPriceCheckedAt());

        Listing otherCurrency = publishedWithVerdict();
        otherCurrency.updateDeclaredData("Title", "Description", BigDecimal.valueOf(10_000_000), "USD", 50_000, null,
                null, null, false);
        assertNull(otherCurrency.getFairPricePosition());
    }

    @Test
    void editingWithTheSamePriceKeepsTheVerdict() throws ReflectiveOperationException {
        Listing listing = publishedWithVerdict();
        listing.updateDeclaredData("Other title", "Other description", new BigDecimal("10000000.00"), "CRC", 51_000,
                null, null, null, true);
        assertEquals("WITHIN", listing.getFairPricePosition());
        assertEquals(CHECKED, listing.getFairPriceCheckedAt());
    }
}
