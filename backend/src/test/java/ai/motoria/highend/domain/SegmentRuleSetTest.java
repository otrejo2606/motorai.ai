package ai.motoria.highend.domain;

import ai.motoria.common.port.ListingSegmentPort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-gama-alta-coleccion: a premium make is always high-end whatever the price; sport or luxury versions of any make
 * too; the price is only an extra route for generalist makes; the backoffice decision always wins.
 */
class SegmentRuleSetTest {

    static final SegmentRuleSet RULES = new SegmentRuleSet(
            List.of("MERCEDES-BENZ", "BMW", "Land Rover", "MINI"),
            List.of("TOYOTA:LAND-CRUISER", "VOLKSWAGEN:TOUAREG"),
            List.of("AMG", "M", "RS", "S line", "GR", "Type R", "Raptor", "Limited"),
            true, new BigDecimal("35000000"), new BigDecimal("505"));

    static ListingSegmentPort.Facts facts(String category, String title, String brand, String model, String makeCode,
                                          String modelCode, String versionCode, String price, String currency) {
        return new ListingSegmentPort.Facts(UUID.randomUUID(), UUID.randomUUID(), "PUBLISHED", category, title, brand,
                model, makeCode, modelCode, versionCode, price == null ? null : new BigDecimal(price), currency, 2015,
                50_000, "MOT-1001", "SAN_JOSE");
    }

    @Test
    void aMercedesC200Amg2013BelowTheThresholdIsHighEndByItsMake() {
        SegmentRuleSet.Evaluation evaluation = RULES.evaluate(facts("CAR", "Mercedes-Benz C200 AMG 2013",
                "Mercedes-Benz", "C200", "MERCEDES-BENZ", "MERCEDES-BENZ.C-CLASS", null, "12900000", "CRC"));

        assertEquals(Set.of(SegmentReason.MAKE, SegmentReason.VERSION), evaluation.reasons());
        assertTrue(SegmentRuleSet.decide(evaluation, null).highEnd());
        assertTrue(evaluation.matched().contains("MERCEDES-BENZ"));
    }

    @Test
    void makesAreComparedAsSlugsWithoutTheCatalog() {
        assertEquals(Set.of(SegmentReason.MAKE), RULES.evaluate(facts("CAR", "Range Rover Sport", "Land Rover",
                "Range Rover Sport", null, null, null, "9000000", "CRC")).reasons());
        assertEquals(Set.of(SegmentReason.MAKE), RULES.evaluate(facts("CAR", "Mini Cooper", "MINI", "Cooper",
                null, null, null, "8000000", "CRC")).reasons());
    }

    @Test
    void sportOrLuxuryVersionsOfAnyMakeAreHighEnd() {
        assertEquals(Set.of(SegmentReason.VERSION), RULES.evaluate(facts("CAR", "Ford F-150 Raptor 2019", "Ford",
                "F-150", "FORD", "FORD.F-150", null, "30000000", "CRC")).reasons());
        assertEquals(Set.of(SegmentReason.VERSION), RULES.evaluate(facts("CAR", "Toyota GR Yaris", "Toyota",
                "Yaris", "TOYOTA", "TOYOTA.YARIS", "TOYOTA.YARIS.2022.GR", "20000000", "CRC")).reasons());
        assertEquals(Set.of(SegmentReason.VERSION), RULES.evaluate(facts("CAR", "Seat Leon S line", "Seat",
                "Leon", null, null, "SEAT.LEON.2018.S-LINE", "9000000", "CRC")).reasons(), "multi word keyword");
    }

    @Test
    void transmissionsAndWordFragmentsDoNotMatchKeywords() {
        assertTrue(RULES.evaluate(facts("CAR", "Toyota Corolla 1.8 M/T", "Toyota", "Corolla", "TOYOTA",
                "TOYOTA.COROLLA", null, "9000000", "CRC")).reasons().isEmpty(), "«M/T» is not the keyword «M»");
        assertTrue(RULES.evaluate(facts("CAR", "Hyundai Grand i10 Ramses", "Hyundai", "Grand i10", null, null,
                null, "6000000", "CRC")).reasons().isEmpty(), "«GR» inside «Grand» is not a word");
    }

    @Test
    void makeAndModelRulesIncludeTheirVariants() {
        assertEquals(Set.of(SegmentReason.MODEL), RULES.evaluate(facts("CAR", "Toyota Land Cruiser Prado TX",
                "Toyota", "Land Cruiser Prado", "TOYOTA", "TOYOTA.LAND-CRUISER-PRADO", null, "25000000", "CRC"))
                .reasons());
        assertTrue(RULES.evaluate(facts("CAR", "Toyota Land Rider", "Toyota", "Land", "TOYOTA", "TOYOTA.LAND",
                null, "5000000", "CRC")).reasons().isEmpty());
    }

    @Test
    void thePriceIsAnExtraRouteForGeneralistMakesAlsoInDollars() {
        assertEquals(Set.of(SegmentReason.PRICE), RULES.evaluate(facts("CAR", "Toyota Hilux 2024", "Toyota",
                "Hilux", "TOYOTA", "TOYOTA.HILUX", null, "36000000", "CRC")).reasons());
        // 70 000 USD × 505 = 35 350 000 CRC
        assertEquals(Set.of(SegmentReason.PRICE), RULES.evaluate(facts("CAR", "Toyota Hilux 2024", "Toyota",
                "Hilux", "TOYOTA", "TOYOTA.HILUX", null, "70000", "USD")).reasons());
        assertTrue(RULES.evaluate(facts("CAR", "Toyota Hilux 2024", "Toyota", "Hilux", "TOYOTA", "TOYOTA.HILUX",
                null, "60000", "USD")).reasons().isEmpty());
        SegmentRuleSet withoutPrice = new SegmentRuleSet(RULES.premiumMakes(), RULES.modelRules(),
                RULES.versionKeywords(), false, RULES.priceThresholdCrc(), RULES.usdCrcRate());
        assertTrue(withoutPrice.evaluate(facts("CAR", "Toyota Hilux 2024", "Toyota", "Hilux", "TOYOTA",
                "TOYOTA.HILUX", null, "90000000", "CRC")).reasons().isEmpty());
    }

    @Test
    void motorcyclesAndTrucksAreLeftOut() {
        assertTrue(RULES.evaluate(facts("MOTORCYCLE", "BMW R 1250 GS", "BMW", "R 1250 GS", "BMW", null, null,
                "15000000", "CRC")).reasons().isEmpty());
        assertTrue(RULES.evaluate(facts("TRUCK", "Mercedes-Benz Actros", "Mercedes-Benz", "Actros", null, null,
                null, "80000000", "CRC")).reasons().isEmpty());
    }

    @Test
    void theManualDecisionOfTheBackofficeWins() {
        SegmentRuleSet.Evaluation none = RULES.evaluate(facts("CAR", "Kia Sorento", "Kia", "Sorento", "KIA",
                "KIA.SORENTO", null, "20000000", "CRC"));
        SegmentRuleSet.Decision included = SegmentRuleSet.decide(none, SegmentOverride.INCLUDE);
        assertTrue(included.highEnd());
        assertEquals(Set.of(SegmentReason.MANUAL), included.reasons());

        SegmentRuleSet.Evaluation bmw = RULES.evaluate(facts("CAR", "BMW 116i", "BMW", "116i", "BMW", null, null,
                "6000000", "CRC"));
        SegmentRuleSet.Decision excluded = SegmentRuleSet.decide(bmw, SegmentOverride.EXCLUDE);
        assertFalse(excluded.highEnd());
        assertEquals(Set.of(SegmentReason.MAKE), excluded.reasons(), "the reasons stay for the backoffice");
    }

    @Test
    void cleansTheListsTypedInTheBackoffice() {
        assertEquals(List.of("AMG", "RS"), SegmentRuleSet.clean(java.util.Arrays.asList(" AMG ", "", null, "amg", "RS")));
        assertEquals("LAND-ROVER", SegmentRuleSet.slug("Land  Rover"));
        assertEquals("ALFA-ROMEO", SegmentRuleSet.slug("Alfa Roméo"));
    }
}
