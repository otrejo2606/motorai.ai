package ai.motoria.catalog.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Same keys as backend/scripts/generar_consumo_epa.py: a name of the EPA and the name of the catalog of the same model
 * must give the same key, or the reference consumption is never found.
 */
class FuelEconomyKeysTest {

    @Test
    void driveBodyAndHybridTokensDoNotChangeTheModel() {
        assertEquals("RAV4", FuelEconomyKeys.modelKey("Toyota", "RAV4"));
        assertEquals("RAV4", FuelEconomyKeys.modelKey("Toyota", "RAV4 Hybrid AWD"));
        assertEquals("RAV4", FuelEconomyKeys.modelKey("Toyota", "RAV4 4WD"));
        assertEquals("COROLLA", FuelEconomyKeys.modelKey("Toyota", "Corolla Wagon"));
        assertEquals("CIVIC", FuelEconomyKeys.modelKey("Honda", "Civic 4Dr"));
        assertEquals("CIVIC", FuelEconomyKeys.modelKey("Honda", "Civic 4-door"));
        assertEquals("FUSION", FuelEconomyKeys.modelKey("Ford", "Fusion Plug-in Hybrid"));
        assertEquals("PRIUSPRIME", FuelEconomyKeys.modelKey("Toyota", "Prius Prime"));
    }

    @Test
    void theCatalogNameAndTheEpaNameOfTheSameModelShareTheKey() {
        assertEquals(FuelEconomyKeys.modelKey("Ford", "F-150"), FuelEconomyKeys.modelKey("Ford", "F150 Pickup 2WD"));
        assertEquals(FuelEconomyKeys.modelKey("Honda", "CR-V"), FuelEconomyKeys.modelKey("Honda", "CR-V 4WD"));
        // The catalog (vPIC) says Mazda3; the EPA says 3.
        assertEquals("3", FuelEconomyKeys.modelKey("Mazda", "Mazda3"));
        assertEquals("3", FuelEconomyKeys.modelKey("Mazda", "3"));
        assertEquals("3", FuelEconomyKeys.modelKey("MAZDA", "MAZDA3"));
        assertEquals("CX5", FuelEconomyKeys.modelKey("Mazda", "CX-5"));
        // The model part of a catalog code (MERCEDES-BENZ.CLASE-C) goes through the same rule.
        assertEquals("CLASEC", FuelEconomyKeys.modelKey("MERCEDES-BENZ", "CLASE-C"));
    }

    @Test
    void aNameMadeOnlyOfNoiseOrOfTheMakeIsKept() {
        assertEquals("PICKUP2WD", FuelEconomyKeys.modelKey("Toyota", "Pickup 2WD"));
        assertEquals("MINI", FuelEconomyKeys.modelKey("MINI", "Mini"));
        assertNull(FuelEconomyKeys.modelKey("Toyota", " - "));
        assertNull(FuelEconomyKeys.modelKey("Toyota", null));
    }

    @Test
    void aFreeNameIsTriedWholeAndThenShorter() {
        assertEquals(List.of("HILUXSR5", "HILUX"), FuelEconomyKeys.candidateKeys("Toyota", "Hilux SR5 4x4"));
        assertEquals(List.of("COROLLA"), FuelEconomyKeys.candidateKeys("Toyota", "Corolla"));
        assertEquals(List.of(), FuelEconomyKeys.candidateKeys("Toyota", ""));
    }

    @Test
    void theMakeUsesTheCodeOfTheCatalog() {
        assertEquals("MERCEDES-BENZ", FuelEconomyKeys.makeCode("Mercedes-Benz"));
        assertEquals("LAND-ROVER", FuelEconomyKeys.makeCode("Land Rover"));
    }
}
