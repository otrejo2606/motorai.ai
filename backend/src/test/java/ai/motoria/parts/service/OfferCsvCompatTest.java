package ai.motoria.parts.service;

import ai.motoria.parts.domain.DriveRequirement;
import ai.motoria.parts.domain.PartOffer;
import ai.motoria.parts.domain.PartsTestData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-accesorios-compatibles: the compatibility columns of the products CSV. */
class OfferCsvCompatTest {

    @Test
    void theCompatibilityColumnsAreKnownAndRead() {
        String csv = "sku;categoria;marca;linea;precio;existencias;provincia;canton;atributos;traccion;carrocerias;"
                + "nota_ajuste\n"
                + "S-1;off-road;Acme;Snorkel;189000;5;Alajuela;Alajuela;accessory=SNORKEL;4x4;SUV|pickup;"
                + "\"Calza con nivelación de 1\"\"\"\n"
                + "A-1;aros;Acme;Aro 17x8;96000;8;Cartago;Cartago;rimDiameter=17|boltPattern=6x139.7|centerBore=106.1;;;\n";
        OfferCsv.Parsed parsed = OfferCsv.parse(csv, 500);
        assertTrue(parsed.errors().isEmpty(), parsed.errors().toString());
        OfferCsv.Requirements snorkel = OfferCsv.requirements(parsed.rows().get(0).values());
        assertEquals(DriveRequirement.FOUR_BY_FOUR, snorkel.drive());
        assertEquals(List.of("SUV", "PICKUP"), snorkel.bodyTypes());
        assertEquals("Calza con nivelación de 1\"", snorkel.note());
        OfferCsv.Requirements wheel = OfferCsv.requirements(parsed.rows().get(1).values());
        assertNull(wheel.drive());
        assertTrue(wheel.bodyTypes().isEmpty());

        PartOffer offer = PartsTestData.item(UUID.randomUUID(), "off-road", 189_000, true, List.of());
        snorkel.applyTo(offer);
        assertEquals(DriveRequirement.FOUR_BY_FOUR, offer.getRequiredDrive());
        assertEquals("Calza con nivelación de 1\"", offer.getFitNote());
    }

    @Test
    void wrongValuesAreReportedWithTheField() {
        IllegalArgumentException drive = assertThrows(IllegalArgumentException.class,
                () -> OfferCsv.requirements(Map.of("traccion", "6x6")));
        assertEquals("requiredDrive", drive.getMessage());
        IllegalArgumentException body = assertThrows(IllegalArgumentException.class,
                () -> OfferCsv.requirements(Map.of("carrocerias", "SUV|4 puertas")));
        assertEquals("bodyTypes", body.getMessage());
        IllegalArgumentException note = assertThrows(IllegalArgumentException.class,
                () -> OfferCsv.requirements(Map.of("nota_ajuste", "x".repeat(121))));
        assertEquals("fitNote", note.getMessage());
    }
}
