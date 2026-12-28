package ai.motoria.listing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit finding 5: the price of a listing in colones and in dollars (V122). */
class NormalizedPriceTest {

    private static final BigDecimal RATE = new BigDecimal("512.35");

    @Test
    void aPriceInColonesKeepsItsAmountAndGetsItsDollars() {
        NormalizedPrice price = NormalizedPrice.of(new BigDecimal("9000000"), "CRC", RATE);

        assertEquals(new BigDecimal("9000000.00"), price.colones());
        assertEquals(new BigDecimal("17566.12"), price.dollars());
        assertEquals(new BigDecimal("512.3500"), price.colonesPerDollar());
    }

    @Test
    void aPriceInDollarsKeepsItsAmountAndGetsItsColones() {
        NormalizedPrice price = NormalizedPrice.of(new BigDecimal("25000"), "USD", RATE);

        assertEquals(new BigDecimal("12808750.00"), price.colones());
        assertEquals(new BigDecimal("25000.00"), price.dollars());
    }

    @Test
    void theCheaperListingIsTheOneWorthLessWhateverItsCurrency() {
        NormalizedPrice colones = NormalizedPrice.of(new BigDecimal("9000000"), "CRC", RATE);
        NormalizedPrice dollars = NormalizedPrice.of(new BigDecimal("25000"), "USD", RATE);

        // The bare amounts say the opposite (9 000 000 > 25 000): that was the finding.
        assertTrue(colones.colones().compareTo(dollars.colones()) < 0);
        assertTrue(colones.dollars().compareTo(dollars.dollars()) < 0);
    }

    @Test
    void nothingIsNormalizedWithoutPriceCurrencyOrAPositiveRate() {
        assertNull(NormalizedPrice.of(null, "CRC", RATE).colones());
        assertNull(NormalizedPrice.of(BigDecimal.TEN, null, RATE).colones());
        assertNull(NormalizedPrice.of(BigDecimal.TEN, "EUR", RATE).dollars());
        assertNull(NormalizedPrice.of(BigDecimal.TEN, "USD", null).colones());
        assertNull(NormalizedPrice.of(BigDecimal.TEN, "USD", BigDecimal.ZERO).colones());
    }

    @Test
    void theListingKeepsItsPublishedPriceAndStoresBothCurrencies() {
        Listing listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "T", "D",
                new BigDecimal("25000"), "USD", 40000);

        listing.normalizePrice(RATE);

        assertEquals(new BigDecimal("25000"), listing.getPrice());
        assertEquals("USD", listing.getCurrency());
        assertEquals(new BigDecimal("12808750.00"), listing.getPriceCrc());
        assertEquals(new BigDecimal("25000.00"), listing.getPriceUsd());
        assertEquals(new BigDecimal("512.3500"), listing.getPriceFxRate());

        // A new rate changes the converted amount only.
        listing.normalizePrice(new BigDecimal("500"));
        assertEquals(new BigDecimal("12500000.00"), listing.getPriceCrc());
        assertEquals(new BigDecimal("25000.00"), listing.getPriceUsd());
    }
}
