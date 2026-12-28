package ai.motoria.listing.service;

import ai.motoria.listing.domain.Fuel;
import ai.motoria.listing.domain.Province;
import ai.motoria.listing.domain.Transmission;
import ai.motoria.listing.dto.ListingImportViews.ParsedListing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingTextParserTest {

    @Test
    void readsATypicalCostaRicanListing() {
        ParsedListing parsed = ListingTextParser.parse("""
                Vendo Toyota Corolla 2018, automático, gasolina, 85.000 km.
                Precio: ₡8.500.000 negociable. Ubicado en Heredia.
                Más fotos en https://otro-sitio.example/anuncio/123
                """);
        assertEquals("Toyota", parsed.brand());
        assertEquals("Corolla", parsed.model());
        assertEquals(2018, parsed.year());
        assertEquals(0, new BigDecimal("8500000").compareTo(parsed.price()));
        assertEquals("CRC", parsed.currency());
        assertEquals(85000, parsed.mileage());
        assertEquals(Transmission.AUTOMATIC, parsed.transmission());
        assertEquals(Fuel.GASOLINE, parsed.fuel());
        assertEquals(Province.HEREDIA, parsed.province());
        assertTrue(parsed.negotiable());
        assertEquals("Toyota Corolla 2018", parsed.title());
        assertEquals(List.of("URL_IGNORED"), parsed.warnings());
        assertFalse(parsed.description().contains("https://"));
    }

    @Test
    void readsDollarsMillionsAndMiles() {
        ParsedListing parsed = ListingTextParser.parse("Hyundai Tucson 2020 diésel manual $18 500, 40 mil km, Alajuela");
        assertEquals(0, new BigDecimal("18500").compareTo(parsed.price()));
        assertEquals("USD", parsed.currency());
        assertEquals(40000, parsed.mileage());
        assertEquals(Fuel.DIESEL, parsed.fuel());
        assertEquals(Transmission.MANUAL, parsed.transmission());
        assertEquals(Province.ALAJUELA, parsed.province());

        assertEquals(0, new BigDecimal("12500000")
                .compareTo(ListingTextParser.parse("Nissan Frontier 2015 en 12,5 millones").price()));
        assertEquals(80450, ListingTextParser.parse("Mazda 3 2016 con 50 000 millas").mileage());
    }

    @Test
    void warnsWhatItCouldNotRead() {
        ParsedListing parsed = ListingTextParser.parse("Carro en buen estado, llamar");
        assertNull(parsed.brand());
        assertEquals(Set.of("BRAND_NOT_FOUND", "YEAR_NOT_FOUND", "PRICE_NOT_FOUND", "MILEAGE_NOT_FOUND"),
                Set.copyOf(parsed.warnings()));
    }

    @Test
    void neverKeepsMarkup() {
        ParsedListing parsed = ListingTextParser.parse("<script>alert(1)</script>Kia Rio 2019 precio fijo");
        assertFalse(parsed.description().contains("<script>"));
        assertFalse(parsed.negotiable());
    }

    /** Audit B3: long runs of digits, separators or spaces are read in linear time (no ReDoS). */
    @Test
    void longRunsOfDigitsAndSpacesDoNotBacktrack() {
        List<String> inputs = List.of("1".repeat(60_000), "1 000".repeat(12_000), "1 ".repeat(30_000),
                "precio" + " ".repeat(60_000), "km" + " ".repeat(60_000), "Toyota" + " ".repeat(60_000) + "!");
        for (String input : inputs) {
            long start = System.nanoTime();
            ListingTextParser.parse(input);
            long millis = (System.nanoTime() - start) / 1_000_000;
            assertTrue(millis < 1500, input.substring(0, 8) + "... took " + millis + " ms");
        }
    }

    @Test
    void boundedPatternsStillReadUsualPrices() {
        assertEquals(new BigDecimal("12500000"), ListingTextParser.parse("Toyota Hilux 2018, 12 500 000 colones").price());
        assertEquals(new BigDecimal("18500"), ListingTextParser.parse("Honda Civic 2019 precio: $18,500").price());
    }
}
