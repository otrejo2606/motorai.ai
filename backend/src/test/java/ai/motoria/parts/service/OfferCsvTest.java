package ai.motoria.parts.service;

import ai.motoria.parts.domain.ProductCondition;
import ai.motoria.parts.domain.TireUsage;
import ai.motoria.parts.domain.VehicleFit;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: reading the CSV of products of a store. */
class OfferCsvTest {

    @Test
    void readsSemicolonsQuotesAndAccents() {
        String csv = "\uFEFFSKU;Marca;Línea;Medida;Uso;Precio;Existencias;Instalación;Retiro;Envío;Provincia;Cantón;Descripción\r\n"
                + "M-1;Michelin;\"Primacy SUV+\";225/55R18;HT;98500;12;sí;sí;no;San José;Escazú;\"Con \"\"válvula\"\" nueva\"\r\n"
                + ";;;;;;;;;;;;\r\n";
        OfferCsv.Parsed parsed = OfferCsv.parse(csv, 500);
        assertTrue(parsed.errors().isEmpty(), parsed.errors().toString());
        assertEquals(1, parsed.rows().size());
        OfferCsv.Row row = parsed.rows().get(0);
        assertEquals(2, row.line());
        assertEquals("Primacy SUV+", row.values().get("linea"));
        assertEquals("Con \"válvula\" nueva", row.values().get("descripcion"));
        assertEquals("Escazú", row.values().get("canton"));
    }

    @Test
    void reportsTheHeader() {
        OfferCsv.Parsed parsed = OfferCsv.parse("sku,marca,color\n1,2,3\n", 500);
        assertTrue(parsed.errors().contains("PARTS_CSV_UNKNOWN_COLUMN:color"));
        assertTrue(parsed.errors().contains("PARTS_CSV_MISSING_COLUMN:precio"));
        assertTrue(parsed.errors().contains("PARTS_CSV_MISSING_COLUMN:medida"));
        assertTrue(OfferCsv.parse("sku,categoria,marca,linea,precio,existencias,provincia,canton\n", 500).errors()
                .isEmpty(), "other categories need no tire size");
        assertFalse(OfferCsv.parse("", 500).errors().isEmpty());
    }

    @Test
    void valuesOfTheCells() {
        assertEquals(Boolean.TRUE, OfferCsv.bool("Sí"));
        assertEquals(Boolean.FALSE, OfferCsv.bool(""));
        assertNull(OfferCsv.bool("quizás"));
        assertEquals(TireUsage.AT, OfferService.usage("todo terreno"));
        assertEquals(TireUsage.HT, OfferService.usage("H/T"));
        assertNull(OfferService.usage("deportiva"));
        assertEquals(new BigDecimal("98500"), OfferService.money("₡98 500"));
        assertEquals(new BigDecimal("98500"), OfferService.money("98.500"));
        assertNull(OfferService.money("noventa"));
        assertEquals(ProductCondition.REFURBISHED, OfferService.condition("Reacondicionado"));
        assertEquals(ProductCondition.NEW, OfferService.condition(""));
        assertNull(OfferService.condition("seminuevo"));
    }

    @Test
    void attributesAndCompatibility() {
        assertEquals(java.util.Map.of("bciGroup", "24F", "cca", "650"), OfferCsv.attributes("bciGroup=24F; cca=650"));
        java.util.List<VehicleFit> fits = OfferCsv.fits("MITSUBISHI.OUTLANDER:2013-2021|TOYOTA");
        assertEquals(new VehicleFit("MITSUBISHI", "MITSUBISHI.OUTLANDER", 2013, 2021), fits.get(0));
        assertEquals(new VehicleFit("TOYOTA", null, null, null), fits.get(1));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> OfferCsv.fits("TOYOTA:dos mil"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> OfferCsv.attributes("sin igual"));
    }
}
