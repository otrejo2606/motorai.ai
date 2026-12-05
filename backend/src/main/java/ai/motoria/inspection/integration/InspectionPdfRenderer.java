package ai.motoria.inspection.integration;

import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.inspection.dto.InspectionReport;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * PDF of the inspection report with Apache PDFBox (F2 design D8). Labels come from inspection/report-labels.json in
 * Spanish and English; only the Helvetica standard font is used, so characters outside its encoding become "?".
 */
@ApplicationScoped
public class InspectionPdfRenderer {

    static final String LABELS_RESOURCE = "inspection/report-labels.json";
    private static final float MARGIN = 50f;
    private static final float WIDTH = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private static final float BODY_SIZE = 10f;
    private static final float TITLE_SIZE = 16f;
    private static final float HEADING_SIZE = 12f;
    private static final float LEADING = 1.4f;
    private static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");

    @Inject
    ObjectMapper objectMapper;

    private JsonNode labels;

    @PostConstruct
    void loadLabels() {
        try (InputStream input = Thread.currentThread().getContextClassLoader().getResourceAsStream(LABELS_RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("Missing resource " + LABELS_RESOURCE);
            }
            labels = objectMapper.readTree(input);
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to read the report labels", exception);
        }
    }

    public byte[] render(InspectionReport report, String language) {
        JsonNode text = labels.path("en".equals(language) ? "en" : "es");
        Formats formats = new Formats(localeOf(language));
        try (PDDocument document = new PDDocument()) {
            Writer writer = new Writer(document);
            writer.line(label(text, "title"), writer.bold, TITLE_SIZE);
            writer.space();
            writer.field(label(text, "inspection"), String.valueOf(report.inspectionId()));
            writer.field(label(text, "level"), report.level() == null ? "-" : label(text.path("levels"), report.level().name()));
            if (report.certificationId() != null) {
                writer.field(label(text, "certificate"), String.valueOf(report.certificationId()));
                writer.field(label(text, "status"), label(text.path("certificationStatus"), report.certificationStatus()));
                writer.field(label(text, "issuedAt"), formats.date(report.issuedAt()));
                writer.field(label(text, "validUntil"), formats.date(report.validUntil()));
                writer.paragraph(label(text, "certificateVerify"));
            } else {
                writer.paragraph(label(text, "notCertified"));
            }
            writer.space();
            InspectionReport.Vehicle vehicle = report.vehicle();
            writer.field(label(text, "vehicle"), join(vehicle.brand(), vehicle.model(), vehicle.year()));
            writer.field(label(text, "mode"), report.mode() == null ? "-" : label(text.path("modes"), report.mode().name()));
            if (report.partner() != null) {
                writer.field(label(text, "partner"), report.partner().name());
                writer.field(label(text, "partnerSeal"), report.partnerSeal() ? label(text, "yes") : label(text, "no"));
            }
            writer.field(label(text, "analyzedAt"), formats.date(report.analyzedAt()));
            writer.field(label(text, "decidedAt"), formats.date(report.decidedAt()));
            if (report.reviewedByAnalyst()) {
                writer.paragraph(label(text, "reviewedByAnalyst"));
            }
            InspectionReport.Model model = report.model();
            writer.field(label(text, "modelVersion"), join(model.provider(), model.model(), model.promptVersion()));

            writer.heading(label(text, "findings"));
            if (report.findings().isEmpty()) {
                writer.paragraph(label(text, "noFindings"));
            }
            for (InspectionReport.Finding finding : report.findings()) {
                String cost = finding.costMin() == null ? "" : " (" + formats.money(finding.costMin()) + " - "
                        + formats.money(finding.costMax()) + " " + nullSafe(report.currency()) + ")";
                writer.paragraph("- " + label(text.path("panels"), finding.panel().name()) + ": "
                        + label(text.path("damageTypes"), finding.damageType().name()) + ", "
                        + label(text.path("severities"), finding.severity().name()) + cost);
            }
            if (!report.findings().isEmpty() && report.totalCostMax() != null) {
                writer.field(label(text, "estimatedCost"), formats.money(report.totalCostMin()) + " - "
                        + formats.money(report.totalCostMax()) + " " + nullSafe(report.currency()));
            }

            writer.heading(label(text, "odometer"));
            String km = report.odometerKm() == null ? "-" : formats.number(report.odometerKm()) + " km";
            writer.paragraph(km + " - " + label(text.path("odometerStatus"), report.odometerStatus()));

            writer.heading(label(text, "consistency"));
            writer.field(label(text, "vin"), match(text, report.vinMatch()));
            writer.field(label(text, "plate"), match(text, report.plateMatch()));
            writer.field(label(text, "color"), match(text, report.colorMatch()));

            if (!report.checklist().isEmpty()) {
                writer.heading(label(text, "checklist"));
                for (InspectionReport.ChecklistLine line : report.checklist()) {
                    String notes = line.notes() == null ? "" : " - " + line.notes();
                    writer.paragraph("- " + label(text.path("checklistItems"), line.code()) + ": "
                            + label(text.path("checklistResults"), line.result().name()) + notes);
                }
                writer.heading(label(text, "obd"));
                if (report.obdCodes().isEmpty()) {
                    writer.paragraph(label(text, "none"));
                }
                for (InspectionReport.Obd obd : report.obdCodes()) {
                    writer.paragraph("- " + obd.code() + (obd.description() == null ? "" : ": " + obd.description()));
                }
            }
            writer.space();
            writer.paragraph(label(text, "disclaimer"));
            writer.close();

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new DependencyUnavailableException(InspectionErrorCodes.INSPECTION_REPORT_FAILED,
                    "The report could not be generated", exception);
        }
    }

    private static String label(JsonNode node, String key) {
        if (key == null) {
            return "-";
        }
        JsonNode value = node.path(key);
        return value.isTextual() ? value.asText() : key;
    }

    private static String match(JsonNode text, Enum<?> value) {
        return value == null ? "-" : label(text.path("match"), value.name());
    }

    /**
     * Locale of the report language: en-US for English, es-CR otherwise.
     */
    static Locale localeOf(String language) {
        return "en".equals(language) ? Locale.forLanguageTag("en-US") : Locale.forLanguageTag("es-CR");
    }

    /**
     * Dates (medium style, Costa Rica zone) and integer amounts in the report locale.
     */
    record Formats(Locale locale) {

        String date(Instant value) {
            return value == null ? "-" : DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(locale)
                    .withZone(ZONE)
                    .format(value);
        }

        String money(BigDecimal value) {
            return value == null ? "-" : NumberFormat.getIntegerInstance(locale).format(value);
        }

        String number(Integer value) {
            return value == null ? "-" : NumberFormat.getIntegerInstance(locale).format(value);
        }
    }

    private static String join(String... values) {
        List<String> parts = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                parts.add(value);
            }
        }
        return parts.isEmpty() ? "-" : String.join(" ", parts);
    }

    private static String nullSafe(String value) {
        return value == null ? "" : value;
    }

    /**
     * Keeps the characters Helvetica can encode (Latin-1 range) and replaces the rest.
     */
    static String encodable(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            if (character == 0x00A0 || character == 0x202F) {
                // Locale grouping separators (non-breaking spaces) print as a plain space.
                builder.append(' ');
                continue;
            }
            boolean printable = (character >= 32 && character < 127) || (character >= 160 && character <= 255);
            builder.append(printable ? character : '?');
        }
        return builder.toString();
    }

    /**
     * Writes lines top to bottom with word wrap and page breaks.
     */
    private static final class Writer {

        private final PDDocument document;
        private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private PDPageContentStream stream;
        private float y;

        Writer(PDDocument document) throws IOException {
            this.document = document;
            newPage();
        }

        void heading(String text) throws IOException {
            space();
            line(text, bold, HEADING_SIZE);
        }

        void field(String name, String value) throws IOException {
            paragraph(name + ": " + value);
        }

        void paragraph(String text) throws IOException {
            for (String line : wrap(encodable(text), regular, BODY_SIZE)) {
                line(line, regular, BODY_SIZE);
            }
        }

        void space() {
            y -= BODY_SIZE;
        }

        void line(String text, PDType1Font font, float size) throws IOException {
            if (y - size * LEADING < MARGIN) {
                newPage();
            }
            y -= size * LEADING;
            stream.beginText();
            stream.setFont(font, size);
            stream.newLineAtOffset(MARGIN, y);
            stream.showText(encodable(text));
            stream.endText();
        }

        void close() throws IOException {
            stream.close();
        }

        private void newPage() throws IOException {
            if (stream != null) {
                stream.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            stream = new PDPageContentStream(document, page);
            y = PDRectangle.A4.getHeight() - MARGIN;
        }

        private static List<String> wrap(String text, PDType1Font font, float size) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder current = new StringBuilder();
            for (String word : text.split(" ")) {
                String candidate = current.isEmpty() ? word : current + " " + word;
                if (font.getStringWidth(candidate) / 1000 * size > WIDTH && !current.isEmpty()) {
                    lines.add(current.toString());
                    current = new StringBuilder(word);
                } else {
                    current = new StringBuilder(candidate);
                }
            }
            if (!current.isEmpty()) {
                lines.add(current.toString());
            }
            return lines;
        }
    }
}
