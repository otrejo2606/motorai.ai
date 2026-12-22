package ai.motoria.inspection.integration;

import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.inspection.domain.DtcCode;
import ai.motoria.inspection.domain.DtcSeverity;
import ai.motoria.inspection.domain.ObdCodeOrigin;
import ai.motoria.inspection.dto.ObdPrintout;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.pdfbox.pdmodel.PDDocument;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Printed OBD report (add-lectura-obd, design D7) with Apache PDFBox: header in the Motoria palette, vehicle, workshop,
 * odometer, table of codes with the severity color, summary, analyst notes, sources of the descriptions and the
 * disclaimer. Labels from inspection/obd-report-labels.json in Spanish and English.
 */
@ApplicationScoped
public class ObdPdfRenderer {

    static final String LABELS_RESOURCE = "inspection/obd-report-labels.json";
    static final Color PETROLEO = new Color(0x13, 0x2C, 0x38);
    static final Color MARFIL = new Color(0xFA, 0xF7, 0xF2);
    static final Color LIMA = new Color(0xC6, 0xF6, 0x32);
    static final Color JADE = new Color(0x00, 0x7F, 0x75);
    static final Color HEADER_FILL = new Color(0xEE, 0xF2, 0xF1);
    private static final float[] COLUMNS = {58f, 62f, 78f, 222f, 75f};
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
            throw new UncheckedIOException("Unable to read the OBD report labels", exception);
        }
    }

    /** Color of a severity: red for critical, amber for high, medium and low, grey for informative. */
    static Color severityColor(DtcSeverity severity) {
        if (severity == null) {
            return new Color(0x98, 0xA2, 0xB3);
        }
        return switch (severity) {
            case CRITICAL -> new Color(0xB4, 0x23, 0x18);
            case HIGH -> new Color(0xDC, 0x68, 0x03);
            case MEDIUM -> new Color(0xF7, 0x90, 0x09);
            case LOW -> new Color(0xFD, 0xB0, 0x22);
            case INFO -> new Color(0x98, 0xA2, 0xB3);
        };
    }

    public byte[] render(ObdPrintout printout, String language) {
        JsonNode text = labels.path("en".equals(language) ? "en" : "es");
        Locale locale = "en".equals(language) ? Locale.forLanguageTag("en-US") : Locale.forLanguageTag("es-CR");
        try (PDDocument document = new PDDocument()) {
            PdfWriter writer = new PdfWriter(document);
            writer.band(label(text, "brand") + "  |  " + label(text, "title"), label(text, "subtitle"), PETROLEO, MARFIL,
                    LIMA);
            String vehicle = join(printout.brand(), printout.model(), printout.year());
            writer.field(label(text, "vehicle"), vehicle);
            if (printout.full()) {
                writer.field(label(text, "plate"), dash(printout.plate()));
                writer.field(label(text, "vin"), dash(printout.vin()));
            }
            writer.field(label(text, "partner"), dash(printout.partnerName()));
            writer.field(label(text, "readAt"), printout.readAt() == null ? "-"
                    : DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).withZone(ZONE)
                            .format(printout.readAt()));
            writer.field(label(text, "odometer"), printout.odometerKm() == null ? "-"
                    : NumberFormat.getIntegerInstance(locale).format(printout.odometerKm()) + " km");
            writer.field(label(text, "protocol"), label(text.path("protocols"),
                    printout.protocol() == null ? null : printout.protocol().name()));
            writer.paragraph(label(text, "inspection") + ": " + printout.inspectionId(), writer.regular(),
                    PdfWriter.SMALL_SIZE, JADE);

            writer.heading(label(text, "codes"));
            if (printout.codes().isEmpty()) {
                writer.paragraph(label(text, "noCodes"));
            } else {
                writer.row(COLUMNS, List.of(label(text, "colCode"), label(text, "colStatus"), label(text, "colSystem"),
                        label(text, "colDescription"), label(text, "colSeverity")), writer.bold(), PdfWriter.SMALL_SIZE,
                        HEADER_FILL, -1, null);
                for (ObdPrintout.Line line : printout.codes()) {
                    String code = line.code() + (line.faultByte() == null ? "" : "-" + line.faultByte());
                    writer.row(COLUMNS, List.of(code,
                                    label(text.path("statuses"), line.status().name()),
                                    line.system() == null ? "-" : label(text.path("systems"), line.system().name()),
                                    description(text, line),
                                    line.severity() == null ? "-" : label(text.path("severities"), line.severity().name())),
                            writer.regular(), PdfWriter.SMALL_SIZE, null, 4, severityColor(line.severity()));
                }
            }

            writer.heading(label(text, "summary"));
            writer.paragraph(label(text, "summaryLine")
                    .replace("{critical}", String.valueOf(printout.count(DtcSeverity.CRITICAL)))
                    .replace("{high}", String.valueOf(printout.count(DtcSeverity.HIGH)))
                    .replace("{medium}", String.valueOf(printout.count(DtcSeverity.MEDIUM)))
                    .replace("{low}", String.valueOf(printout.count(DtcSeverity.LOW)))
                    .replace("{info}", String.valueOf(printout.count(DtcSeverity.INFO))));
            if (printout.codes().stream().anyMatch(ObdPrintout.Line::critical)) {
                writer.paragraph(label(text, "sealNote"), writer.bold(), PdfWriter.BODY_SIZE, severityColor(DtcSeverity.CRITICAL));
            }
            if (printout.aiUsed() || printout.codes().stream().anyMatch(line -> line.origin() == ObdCodeOrigin.AI)) {
                writer.paragraph(label(text, "aiNote"));
            }
            if (printout.analystNotes() != null && !printout.analystNotes().isBlank()) {
                writer.heading(label(text, "analystNotes"));
                writer.paragraph(printout.analystNotes());
            }
            writer.heading(label(text, "sources"));
            writer.paragraph(printout.sources().isEmpty() ? label(text, "sourcesNone") : String.join("; ", printout.sources()));
            writer.space();
            writer.paragraph(label(text, "disclaimer"), writer.bold(), PdfWriter.BODY_SIZE, PETROLEO);
            writer.close();
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new DependencyUnavailableException(InspectionErrorCodes.INSPECTION_REPORT_FAILED,
                    "The OBD report could not be generated", exception);
        }
    }

    /** Catalog description; otherwise the scanner's, marked as such; otherwise "no description". */
    static String description(JsonNode text, ObdPrintout.Line line) {
        String value;
        if (line.catalogDescription() != null) {
            value = line.catalogDescription();
        } else if (line.scannerDescription() != null) {
            value = line.scannerDescription() + " " + label(text, "scannerMark");
        } else {
            value = DtcCode.isManufacturerSpecific(line.code()) ? label(text, "manufacturerNoDescription")
                    : label(text, "noDescription");
        }
        return line.origin() == ObdCodeOrigin.AI ? value + " (" + label(text, "originAi") + ")" : value;
    }

    private static String label(JsonNode node, String key) {
        if (key == null) {
            return "-";
        }
        JsonNode value = node.path(key);
        return value.isTextual() ? value.asText() : key;
    }

    private static String dash(String value) {
        return value == null || value.isBlank() ? "-" : value;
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
}
