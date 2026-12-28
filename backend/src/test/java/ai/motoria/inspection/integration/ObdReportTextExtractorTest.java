package ai.motoria.inspection.integration;

import ai.motoria.common.exception.MotoriaException;
import ai.motoria.inspection.domain.ObdReportParser;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-obd: file of any scanner (PDF, CSV, TXT, photo) to text or to images for the AI reading. */
class ObdReportTextExtractorTest {

    private static final int MAX = 5 * 1024 * 1024;

    static byte[] pdf(List<String> lines, int pages, boolean encrypted) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (int page = 0; page < pages; page++) {
                PDPage pdPage = new PDPage();
                document.addPage(pdPage);
                if (lines.isEmpty()) {
                    continue;
                }
                try (PDPageContentStream stream = new PDPageContentStream(document, pdPage)) {
                    stream.beginText();
                    stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                    stream.newLineAtOffset(50, 700);
                    for (String line : lines) {
                        stream.showText(line);
                        stream.newLineAtOffset(0, -16);
                    }
                    stream.endText();
                }
            }
            if (encrypted) {
                StandardProtectionPolicy policy = new StandardProtectionPolicy("owner", "user", new AccessPermission());
                policy.setEncryptionKeyLength(128);
                document.protect(policy);
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void pdfWithTextIsReadByTheRules() throws IOException {
        byte[] pdf = pdf(List.of("Reporte de diagnostico", "VIN: 9ZZMTRA12PC000184", "P0302 Falla de encendido cilindro 2 Activo",
                "C0035 Sensor rueda Pendiente"), 1, false);

        ObdReportTextExtractor.Extracted extracted = ObdReportTextExtractor.extract("reporte.pdf", b64(pdf), null, MAX, 30);

        assertEquals(ObdReportTextExtractor.PDF, extracted.contentType());
        assertTrue(extracted.hasText());
        ObdReportParser.ParsedReport report = ObdReportParser.parse(extracted.text());
        assertEquals(List.of("P0302", "C0035"), report.codes().stream().map(ObdReportParser.ParsedCode::code).toList());
        assertEquals("9ZZMTRA12PC000184", report.vin());
    }

    @Test
    void scannedPdfWithoutTextBecomesImagesForTheAi() throws IOException {
        ObdReportTextExtractor.Extracted extracted = ObdReportTextExtractor.extract("scan.pdf", b64(pdf(List.of(), 2, false)),
                null, MAX, 30);

        assertFalse(extracted.hasText());
        assertEquals(2, extracted.imagesBase64().size());
    }

    @Test
    void encryptedPdfIsRefused() throws IOException {
        byte[] pdf = pdf(List.of("P0301"), 1, true);

        assertEquals(InspectionErrorCodes.INSPECTION_OBD_REPORT_ENCRYPTED,
                assertThrows(MotoriaException.class, () -> ObdReportTextExtractor.extract("x.pdf", b64(pdf), null, MAX, 30)).getCode());
    }

    @Test
    void tooManyPagesAndTooLargeAreRefused() throws IOException {
        byte[] pdf = pdf(List.of("P0301"), 3, false);

        assertEquals(InspectionErrorCodes.INSPECTION_OBD_REPORT_TOO_MANY_PAGES,
                assertThrows(MotoriaException.class, () -> ObdReportTextExtractor.extract("x.pdf", b64(pdf), null, MAX, 2)).getCode());
        assertEquals(InspectionErrorCodes.INSPECTION_OBD_REPORT_TOO_LARGE,
                assertThrows(MotoriaException.class, () -> ObdReportTextExtractor.extract("x.pdf", b64(pdf), null, 100, 30)).getCode());
    }

    @Test
    void photoGoesToTheAi() throws IOException {
        byte[] png;
        try (InputStream input = getClass().getResourceAsStream("/obd/09-foto-escaner.png")) {
            png = input.readAllBytes();
        }

        ObdReportTextExtractor.Extracted extracted = ObdReportTextExtractor.extract("foto.png", b64(png), null, MAX, 30);

        assertEquals("image/png", extracted.contentType());
        assertFalse(extracted.hasText());
        assertEquals(List.of(b64(png)), extracted.imagesBase64());
        assertEquals("image/jpeg", ObdReportTextExtractor.imageType(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}));
        assertEquals("image/webp", ObdReportTextExtractor.imageType("RIFF0000WEBPVP8 ".getBytes()));
        assertEquals("image/heic", ObdReportTextExtractor.imageType("0000ftypheic0000".getBytes()));
    }

    @Test
    void textInWindows1252AndPastedText() {
        byte[] latin = "Código P0301 – Falla de encendido".getBytes(Charset.forName("windows-1252"));

        ObdReportTextExtractor.Extracted file = ObdReportTextExtractor.extract("r.txt", b64(latin), null, MAX, 30);
        assertTrue(file.text().contains("Código P0301"));

        ObdReportTextExtractor.Extracted pasted = ObdReportTextExtractor.extract(null, null, "P0420 pendiente", MAX, 30);
        assertEquals("P0420 pendiente", pasted.text());
    }

    @Test
    void emptyInputIsRefused() {
        assertEquals(InspectionErrorCodes.INSPECTION_OBD_REPORT_EMPTY,
                assertThrows(MotoriaException.class, () -> ObdReportTextExtractor.extract(null, null, "  ", MAX, 30)).getCode());
    }
}
