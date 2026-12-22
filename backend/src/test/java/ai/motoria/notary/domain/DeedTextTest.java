package ai.motoria.notary.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Templates, restricted Markdown, amounts in words and the diff between versions (add-modulo-notarios D8). */
class DeedTextTest {

    @Test
    void variablesAreReplacedAndMissingOnesStayVisible() {
        String text = DeedText.render("Vende **{{vendedor.nombre}}**, cédula {{ vendedor.cedula }}, placa {{vehiculo.placa}}.",
                Map.of("vendedor.nombre", "Persona *vendedora*", "vehiculo.placa", "DEMO001"));

        assertEquals("Vende **Persona vendedora**, cédula [vendedor.cedula pendiente], placa DEMO001.", text);
        assertEquals(List.of("vendedor.cedula"), DeedText.pending(text));
    }

    @Test
    void htmlAndUnknownVariablesAreRejected() {
        assertTrue(DeedText.problems("PRIMERO: <script>alert(1)</script>").contains("HTML is not allowed"));
        assertTrue(DeedText.problems("<b>negrita</b>").contains("HTML is not allowed"));
        assertTrue(DeedText.problems("{{vendedor.salario}}").get(0).startsWith("unknown variables"));
        assertTrue(DeedText.problems("El precio es menor < al fiscal y {{precio.letras}}").isEmpty());
        assertFalse(DeedText.problems("").isEmpty());
    }

    @Test
    void markdownBlocksAndSpans() {
        List<DeedText.Block> blocks = DeedText.blocks("# ESCRITURA\n\nPRIMERO: **negrita** y *cursiva*\n- uno");

        assertEquals(DeedText.Block.Kind.HEADING, blocks.get(0).kind());
        assertEquals(DeedText.Block.Kind.SPACE, blocks.get(1).kind());
        assertEquals(DeedText.Block.Kind.ITEM, blocks.get(3).kind());
        List<DeedText.Span> spans = DeedText.spans(blocks.get(2).text());
        assertEquals(new DeedText.Span("negrita", true, false), spans.get(1));
        assertEquals(new DeedText.Span("cursiva", false, true), spans.get(3));
    }

    @Test
    void amountsInWordsAsDeedsWriteThem() {
        assertEquals("DIECIOCHO MILLONES QUINIENTOS MIL COLONES", DeedText.colonesInWords(new BigDecimal("18500000")));
        assertEquals("UN MILLÓN CIEN MIL UN COLONES", DeedText.colonesInWords(new BigDecimal("1100001")));
        assertEquals("VEINTIÚN MILLONES CUATROCIENTOS TREINTA Y DOS MIL CIENTO VEINTICINCO COLONES",
                DeedText.colonesInWords(new BigDecimal("21432125")));
        assertEquals("₡18 500 000", DeedText.colones(new BigDecimal("18500000.00")));
    }

    @Test
    void theDiffMarksAddedAndRemovedWords() {
        List<TextDiff.Part> parts = TextDiff.diff("que el vendedor declara recibidos en efectivo",
                "que el vendedor declara recibidos mediante depósito en garantía");

        assertTrue(TextDiff.changed(parts));
        assertTrue(parts.stream().anyMatch(p -> p.op() == TextDiff.Op.REMOVED && p.text().contains("efectivo")));
        assertTrue(parts.stream().anyMatch(p -> p.op() == TextDiff.Op.ADDED && p.text().contains("depósito")));
        assertFalse(TextDiff.changed(TextDiff.diff("igual", "igual")));
    }
}
