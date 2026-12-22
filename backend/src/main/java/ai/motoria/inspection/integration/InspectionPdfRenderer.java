package ai.motoria.inspection.integration;

import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.inspection.dto.InspectionReport;
import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.apache.pdfbox.pdmodel.PDDocument;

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
    private static final float TITLE_SIZE = 16f;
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
        return render(report, language, null);
    }

    /**
     * @param tive confirmed TIVE card of the listing (add-lectura-tive-dekra), null when there is none. Only the name
     *             of the source is printed, never a logo of DEKRA, MOPT or COSEVI.
     */
    public byte[] render(InspectionReport report, String language, TiveViews.Printout tive) {
        JsonNode text = labels.path("en".equals(language) ? "en" : "es");
        Formats formats = new Formats(localeOf(language));
        try (PDDocument document = new PDDocument()) {
            PdfWriter writer = new PdfWriter(document);
            writer.line(label(text, "title"), writer.bold(), TITLE_SIZE);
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
                    String description = obd.description() != null ? obd.description() : obd.scannerDescription();
                    writer.paragraph("- " + obd.code() + (description == null ? "" : ": " + description));
                }
            }
            if (tive != null) {
                tive(writer, text.path("tive"), formats, tive);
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

    /** add-lectura-tive-dekra: the confirmed TIVE card, without plate, VIN or card number. */
    static void tive(PdfWriter writer, JsonNode text, Formats formats, TiveViews.Printout tive) throws IOException {
        writer.heading(label(text, "title"));
        writer.field(label(text, "result"), label(text.path("outcomes"), tive.outcome() == null ? null : tive.outcome().name())
                + (tive.resultText() == null ? "" : " (" + tive.resultText() + ")"));
        if (tive.serviceType() != null) {
            writer.field(label(text, "service"), tive.serviceType());
        }
        writer.field(label(text, "inspectionDate"), formats.localDate(tive.inspectionDate()));
        if (tive.validUntil() != null) {
            writer.field(label(text, "validUntil"), formats.monthYear(tive.validUntil())
                    + (tive.valid() ? "" : " (" + label(text, "expired") + ")"));
        }
        if (tive.outcome() != null && !tive.outcome().passed()) {
            writer.paragraph(tive.reinspectionDeadline() == null ? label(text, "reinspectionNoDate")
                    : label(text, "reinspection") + " " + formats.localDate(tive.reinspectionDeadline()));
        }
        if (tive.odometerKm() != null) {
            writer.field(label(text, "odometer"), formats.number(tive.odometerKm()) + " km");
        }
        writer.paragraph(label(text, "defects") + ":");
        if (tive.defects().isEmpty()) {
            writer.paragraph(label(text, "noDefects"));
        }
        for (TiveViews.DefectView defect : tive.defects()) {
            String rating = defect.rating() == null ? "-" : label(text.path("ratings"), defect.rating().name());
            writer.paragraph("- [" + rating + "] " + join(defect.code(), defect.group(), defect.description()));
        }
        if (!tive.measurements().isEmpty()) {
            writer.paragraph(label(text, "measurements") + ":");
            for (var measurement : tive.measurements()) {
                writer.paragraph("- " + label(text.path("measurementKinds"), measurement.kind()) + ": " + measurement.value());
            }
        }
        if (tive.verifiedAt() != null) {
            writer.paragraph(label(text, "verifiedAt") + " " + formats.date(tive.verifiedAt()));
        }
        writer.paragraph(label(text, "source"));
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

        String localDate(java.time.LocalDate value) {
            return value == null ? "-" : DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(value);
        }

        String monthYear(java.time.YearMonth value) {
            return value == null ? "-" : DateTimeFormatter.ofPattern("MMMM yyyy", locale).format(value);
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
        return PdfWriter.encodable(value);
    }
}
