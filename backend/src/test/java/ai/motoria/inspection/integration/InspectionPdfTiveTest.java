package ai.motoria.inspection.integration;

import ai.motoria.inspection.domain.TiveData;
import ai.motoria.inspection.domain.TiveEffect;
import ai.motoria.inspection.domain.TiveOutcome;
import ai.motoria.inspection.domain.TiveRating;
import ai.motoria.inspection.dto.TiveViews;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-tive-dekra: the confirmed TIVE card in the printed inspection report, with its source and no logos. */
class InspectionPdfTiveTest {

    private static String render(String language) throws IOException {
        JsonNode labels;
        try (InputStream input = InspectionPdfTiveTest.class.getClassLoader()
                .getResourceAsStream(InspectionPdfRenderer.LABELS_RESOURCE)) {
            labels = new ObjectMapper().readTree(input).path(language);
        }
        TiveViews.Printout printout = new TiveViews.Printout(TiveOutcome.UNFAVORABLE, "Desfavorable", "ITV Periódica",
                LocalDate.of(2026, 12, 16), YearMonth.of(2027, 12), true, LocalDate.of(2027, 1, 15), 134980,
                List.of(new TiveViews.DefectView("5.1", "Frenos", "(5.1.3) Desequilibrio de frenado", TiveRating.GRAVE,
                        TiveEffect.REINSPECTION)),
                List.of(new TiveData.Measurement("BRAKES", "DESEQUILIBRIO=1SEje:34%")), Instant.parse("2026-12-20T15:00:00Z"));
        try (PDDocument document = new PDDocument()) {
            PdfWriter writer = new PdfWriter(document);
            InspectionPdfRenderer.tive(writer, labels.path("tive"),
                    new InspectionPdfRenderer.Formats(InspectionPdfRenderer.localeOf(language)), printout);
            writer.close();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            try (PDDocument read = Loader.loadPDF(output.toByteArray())) {
                return new PDFTextStripper().getText(read).replaceAll("\\s+", " ");
            }
        }
    }

    @Test
    void spanishSectionHasResultDefectsDeadlineAndSource() throws IOException {
        String text = render("es");

        for (String expected : List.of("Revisión técnica vehicular (tarjeta TIVE)", "Desfavorable (requiere reinspección)",
                "Requiere nueva inspección DEKRA a más tardar el", "[Grave] 5.1 Frenos", "980 km",
                "Fuente: tarjeta TIVE de DEKRA")) {
            assertTrue(text.contains(expected), expected + " in " + text);
        }
        assertFalse(text.toLowerCase(Locale.ROOT).contains("cosevi"));
    }

    @Test
    void englishSection() throws IOException {
        String text = render("en");

        assertTrue(text.contains("Source: DEKRA TIVE card"), text);
        assertTrue(text.contains("Fail (re-inspection required)"), text);
    }
}
