package ai.motoria.inspection.integration;

import ai.motoria.common.port.ObdProtocol;
import ai.motoria.inspection.domain.DtcSeverity;
import ai.motoria.inspection.domain.DtcSystem;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.domain.ObdCodeStatus;
import ai.motoria.inspection.dto.ObdPrintout;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-obd (design D7): printed OBD report. */
class ObdPdfRendererTest {

    private static ObdPdfRenderer renderer() {
        ObdPdfRenderer renderer = new ObdPdfRenderer();
        renderer.objectMapper = new ObjectMapper();
        renderer.loadLabels();
        return renderer;
    }

    private static ObdPrintout printout(boolean full) {
        return new ObdPrintout(UUID.randomUUID(), full, "Marca Demo", "Modelo X", "2016", "ABC123", "9ZZMTRA12PC000184",
                "Taller Ficticio del Valle", Instant.parse("2026-12-20T15:00:00Z"), 84250, ObdProtocol.OBD_II, List.of(
                new ObdPrintout.Line("P0217", null, ObdCodeStatus.ACTIVE, DtcSystem.POWERTRAIN,
                        "Sobrecalentamiento del motor", null, DtcSeverity.CRITICAL, ObdCodeOrigin.RULES, true),
                new ObdPrintout.Line("P1999", "4B", ObdCodeStatus.ACTIVE, DtcSystem.POWERTRAIN, null,
                        "Vendor specific text", DtcSeverity.MEDIUM, ObdCodeOrigin.AI, false),
                new ObdPrintout.Line("P0420", null, ObdCodeStatus.PENDING, DtcSystem.POWERTRAIN,
                        "Eficiencia del catalizador", null, DtcSeverity.LOW, ObdCodeOrigin.MANUAL, false)),
                full ? "Revisar radiador" : null, List.of("Motoria (demo)"), true);
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    @Test
    void fullReportHasCodesSummaryNotesSourcesAndDisclaimer() throws IOException {
        String text = text(renderer().render(printout(true), "es"));

        String flat = text.replaceAll("\\s+", " ");
        for (String expected : List.of("Informe de lectura OBD", "P0217", "Sobrecalentamiento del motor", "Crítica",
                "P1999-4B", "(del escáner)", "leído con IA", "ABC123", "9ZZMTRA12PC000184",
                "Revisar radiador", "Motoria (demo)", "Taller Ficticio del Valle", "1 críticos",
                "Las descripciones son orientativas; el diagnóstico final corresponde al taller.")) {
            assertTrue(flat.contains(expected), expected);
        }
    }

    @Test
    void publicReportHasNoPlateVinOrNotesAndEnglishLabels() throws IOException {
        String text = text(renderer().render(printout(false), "en"));

        for (String expected : List.of("OBD reading report", "Critical", "(from the scanner)")) {
            assertTrue(text.contains(expected), expected);
        }
        for (String hidden : List.of("ABC123", "9ZZMTRA12PC000184", "Revisar radiador")) {
            assertFalse(text.contains(hidden), hidden);
        }
    }

    @Test
    void reportWithoutCodesSaysSo() throws IOException {
        ObdPrintout empty = new ObdPrintout(UUID.randomUUID(), false, null, null, null, null, null, null, null, null,
                ObdProtocol.OBD_II, List.of(), null, List.of(), false);

        assertTrue(text(renderer().render(empty, "es")).contains("El escáner no reportó códigos de falla."));
    }
}
