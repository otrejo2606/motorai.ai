package ai.motoria.ai.service;

import ai.motoria.ai.domain.ReferencePrice;
import ai.motoria.common.port.MarketListing;
import ai.motoria.common.port.MarketQuery;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-catalogo-vehiculos (design D7): the fair price compares by catalog model when both sides have one, with the
 * brand and model text as fallback, and prefers the reference prices of the version of the listing. Written, not run.
 */
class CatalogPricingRulesTest {

    private static MarketListing listing(String brand, String model, String modelCode, String versionCode) {
        return new MarketListing(UUID.randomUUID(), MarketListing.PUBLISHED, "CR", "CAR", brand + " " + model, brand,
                model, 2020, 40000, new BigDecimal("12000000"), "CRC", "SEDAN", "GASOLINE", "AUTOMATIC", null, null,
                null, 4, 5, 1800, null, null, null, null, false, "REGISTRY_VERIFIED", List.of(), null, 0, null, false,
                null, null, null, modelCode, versionCode);
    }

    private static ReferencePrice reference(String versionCode) {
        LocalDate today = LocalDate.of(2026, 12, 1);
        ReferencePrice reference = ReferencePrice.load("CR", "Toyota", "Corolla", 2020, null, null, null,
                new BigDecimal("12500000"), "CRC", "Lista agencia", today, today, today.plusYears(1), null);
        return versionCode == null ? reference : reference.withCatalog("TOYOTA.COROLLA", versionCode);
    }

    @Test
    void theSameCatalogModelIsTheSameModelWhateverTheText() {
        assertTrue(ComparableRules.sameModel(listing("TOYOTA", "COROLLA", "TOYOTA.COROLLA", null),
                listing("Toyota", "Corolla Cross", "TOYOTA.COROLLA", null)));
        assertFalse(ComparableRules.sameModel(listing("Toyota", "Corolla", "TOYOTA.COROLLA", null),
                listing("Toyota", "Corolla", "TOYOTA.COROLLA-CROSS", null)));
        // Without a code on one side, the text decides as before.
        assertTrue(ComparableRules.sameModel(listing("Toyota", "Corolla", "TOYOTA.COROLLA", null),
                listing("TOYOTA", "COROLLA", null, null)));
    }

    @Test
    void thePricingQueryCarriesTheCatalogModel() {
        MarketListing subject = listing("Toyota", "Corolla", "TOYOTA.COROLLA", null);
        MarketQuery query = new ComparableRules(PricingParameters.defaults()).pricingQuery(subject);
        assertEquals("TOYOTA.COROLLA", query.catalogModelCode());
        assertEquals("Toyota", query.brand());
    }

    @Test
    void theOldConstructorsKeepNoCatalogCodes() {
        MarketQuery query = new MarketQuery("CR", "CRC", null, "Toyota", "Corolla", null, List.of(), List.of(),
                List.of(), null, null, null, null, null, null, null, false, 10);
        assertNull(query.catalogModelCode());
        assertNull(listing("Toyota", "Corolla", null, null).catalogVersionCode());
    }

    @Test
    void theReferencesOfTheVersionAreUsedWhenThereAreAny() {
        ReferencePrice xei = reference("TOYOTA.COROLLA.2018.XEI");
        ReferencePrice plain = reference(null);
        ReferencePrice le = reference("TOYOTA.COROLLA.2018.LE");

        assertEquals(List.of(xei), FairPriceService.sameVersion(List.of(xei, plain, le), "TOYOTA.COROLLA.2018.XEI"));
        assertEquals(List.of(xei, plain, le),
                FairPriceService.sameVersion(List.of(xei, plain, le), "TOYOTA.COROLLA.2020.SE"));
        assertEquals(List.of(xei, plain), FairPriceService.sameVersion(List.of(xei, plain), null));
    }

    @Test
    void aReferenceVersionNeedsItsModel() {
        assertThrows(IllegalArgumentException.class, () -> reference(null).withCatalog(null, "TOYOTA.COROLLA.2018.XEI"));
    }
}
