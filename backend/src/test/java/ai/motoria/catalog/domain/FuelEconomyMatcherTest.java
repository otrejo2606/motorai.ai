package ai.motoria.catalog.domain;

import ai.motoria.catalog.domain.FuelEconomyMatcher.Level;
import ai.motoria.catalog.domain.FuelEconomyMatcher.Match;
import ai.motoria.catalog.domain.FuelEconomyMatcher.Query;
import ai.motoria.catalog.domain.FuelEconomyMatcher.Row;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FuelEconomyMatcherTest {

    /** Corolla 2015 as the EPA publishes it, plus a hybrid RAV4 and a Leaf. */
    private static final List<Row> ROWS = List.of(
            row("COROLLA", 2015, 1800, "GASOLINA", "AUTOMATICA", "FWD", "11.5", "14.9", "12.8"),
            row("COROLLA", 2015, 1800, "GASOLINA", "CVT", "FWD", "12.1", "15.5", "13.4"),
            row("COROLLA", 2015, 1800, "GASOLINA", "MANUAL", "FWD", "11.9", "15.3", "13.2"),
            row("COROLLA", 2013, 1800, "GASOLINA", "AUTOMATICA", "FWD", "11.1", "14.5", "12.3"),
            row("RAV4", 2019, 2500, "GASOLINA", "AUTOMATICA", "AWD", "11.1", "14.2", "12.3"),
            row("RAV4", 2019, 2500, "GASOLINA", "AUTOMATICA", "FWD", "11.1", "14.9", "12.8"),
            row("RAV4", 2019, 2500, "HIBRIDO", "CVT", "AWD", "17.4", "16.2", "17.0"),
            new Row("LEAF", 2018, null, "ELECTRICO", "AUTOMATICA", "FWD", null, null, null, new BigDecimal("18.6"),
                    "EPA", "fueleconomy.gov/id/39860"));

    @Test
    void exactWhenYearEngineFuelAndGearboxMatch() {
        Match match = match(new Query(List.of("COROLLA"), 2015, 1798, "GASOLINA", "MANUAL", null)).orElseThrow();

        assertEquals(Level.EXACT, match.level());
        assertFalse(match.approximate());
        assertEquals(2015, match.referenceYear());
        assertEquals(1, match.variants());
        assertEquals(new BigDecimal("11.9"), match.cityKml());
        assertEquals(new BigDecimal("15.3"), match.highwayKml());
        assertEquals(new BigDecimal("13.2"), match.combinedKml());
        assertEquals("EPA", match.source());
    }

    @Test
    void anAutomaticMatchesItsOwnKindFirstAndAnyAutomaticOtherwise() {
        assertEquals(new BigDecimal("13.4"), match(new Query(List.of("COROLLA"), 2015, 1800, "GASOLINA", "CVT", null))
                .orElseThrow().combinedKml());
        // «Doble embrague» does not exist for this model: the automatics of the year are averaged, still exact.
        Match dualClutch = match(new Query(List.of("COROLLA"), 2015, 1800, "GASOLINA", "DCT", null)).orElseThrow();
        assertEquals(Level.EXACT, dualClutch.level());
        assertEquals(2, dualClutch.variants());
        assertEquals(new BigDecimal("13.1"), dualClutch.combinedKml());
    }

    @Test
    void withoutGearboxTheVariantsOfTheEngineAreAveraged() {
        Match match = match(new Query(List.of("COROLLA"), 2015, 1800, "GASOLINA", null, null)).orElseThrow();

        assertEquals(Level.NO_TRANSMISSION, match.level());
        assertTrue(match.approximate());
        assertEquals(3, match.variants());
        // (12.8 + 13.4 + 13.2) / 3 = 13.13
        assertEquals(new BigDecimal("13.1"), match.combinedKml());
    }

    @Test
    void withoutThatEngineOnlyYearAndFuelMatch() {
        Match unknownEngine = match(new Query(List.of("COROLLA"), 2015, null, "GASOLINA", "MANUAL", null))
                .orElseThrow();
        assertEquals(Level.NO_DISPLACEMENT, unknownEngine.level());
        assertEquals(3, unknownEngine.variants());

        Match otherEngine = match(new Query(List.of("COROLLA"), 2015, 1600, "GASOLINA", "MANUAL", null))
                .orElseThrow();
        assertEquals(Level.NO_DISPLACEMENT, otherEngine.level());
    }

    @Test
    void theNearestYearWithinTwoIsUsedAndSaidSo() {
        // 2014 has no rows: 2013 and 2015 are both one year away, the older one wins.
        Match match = match(new Query(List.of("COROLLA"), 2014, 1800, "GASOLINA", "AUTOMATICA", null)).orElseThrow();
        assertEquals(Level.NEAREST_YEAR, match.level());
        assertEquals(2013, match.referenceYear());
        assertEquals(new BigDecimal("12.3"), match.combinedKml());

        assertEquals(2015, match(new Query(List.of("COROLLA"), 2017, 1800, "GASOLINA", "MANUAL", null)).orElseThrow()
                .referenceYear());
        assertTrue(match(new Query(List.of("COROLLA"), 2018, 1800, "GASOLINA", "MANUAL", null)).isEmpty(),
                "three years away is not a reference");
    }

    @Test
    void neverAFigureOfAnotherFuelNorOfAnotherModel() {
        assertTrue(match(new Query(List.of("COROLLA"), 2015, 1800, "DIESEL", "MANUAL", null)).isEmpty());
        assertTrue(match(new Query(List.of("COROLLA"), 2015, 1800, "GLP", "MANUAL", null)).isEmpty());
        assertTrue(match(new Query(List.of("HILUX"), 2015, 2400, "DIESEL", "MANUAL", null)).isEmpty());
        assertTrue(match(new Query(List.of(), 2015, 1800, "GASOLINA", null, null)).isEmpty());
        assertTrue(FuelEconomyMatcher.match(new Query(List.of("COROLLA"), 2015, null, null, null, null), List.of())
                .isEmpty());
    }

    @Test
    void theHybridAndTheGasolineOfTheSameModelAreNeverMixed() {
        Match hybrid = match(new Query(List.of("RAV4"), 2019, 2500, "HIBRIDO", "AUTOMATICA", null)).orElseThrow();
        assertEquals(new BigDecimal("17.0"), hybrid.combinedKml());
        assertEquals(1, hybrid.variants());

        // Fuel not declared: the most frequent one (gasoline), and never «the very version».
        Match unknown = match(new Query(List.of("RAV4"), 2019, 2500, null, "AUTOMATICA", null)).orElseThrow();
        assertEquals("GASOLINA", unknown.fuelType());
        assertEquals(2, unknown.variants());
        assertEquals(Level.NO_TRANSMISSION, unknown.level());
    }

    @Test
    void theDriveNarrowsTheVariantsWhenARowHasIt() {
        Match awd = match(new Query(List.of("RAV4"), 2019, 2500, "GASOLINA", "AUTOMATICA", "AWD")).orElseThrow();
        assertEquals(1, awd.variants());
        assertEquals(new BigDecimal("12.3"), awd.combinedKml());
        // 4x4 declared, the source says AWD: all driven wheels.
        assertEquals(new BigDecimal("12.3"), match(new Query(List.of("RAV4"), 2019, 2500, "GASOLINA", "AUTOMATICA",
                "4X4")).orElseThrow().combinedKml());
        Match unknown = match(new Query(List.of("RAV4"), 2019, 2500, "GASOLINA", "AUTOMATICA", null)).orElseThrow();
        assertEquals(2, unknown.variants());
        assertEquals(new BigDecimal("12.6"), unknown.combinedKml());
    }

    @Test
    void anElectricVehicleHasNoKmPerLiterButKwh() {
        Match leaf = match(new Query(List.of("LEAF"), 2018, null, "ELECTRICO", "AUTOMATICA", "FWD")).orElseThrow();

        assertEquals(Level.EXACT, leaf.level());
        assertNull(leaf.combinedKml());
        assertEquals(new BigDecimal("18.6"), leaf.kwhPer100Km());
    }

    @Test
    void aShorterNameOfAFreeModelIsAlwaysApproximate() {
        Match match = match(new Query(List.of("COROLLALE", "COROLLA"), 2015, 1800, "GASOLINA", "MANUAL", null))
                .orElseThrow();

        assertEquals(Level.EXACT, match.level());
        assertTrue(match.approximateModel());
        assertTrue(match.approximate());
    }

    private static Optional<Match> match(Query query) {
        return FuelEconomyMatcher.match(query, ROWS);
    }

    private static Row row(String model, int year, Integer cc, String fuel, String transmission, String drive,
                           String city, String highway, String combined) {
        return new Row(model, year, cc, fuel, transmission, drive, new BigDecimal(city), new BigDecimal(highway),
                new BigDecimal(combined), null, "EPA", "fueleconomy.gov/id/1");
    }
}
