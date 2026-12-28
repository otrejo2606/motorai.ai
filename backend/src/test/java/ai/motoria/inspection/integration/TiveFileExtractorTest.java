package ai.motoria.inspection.integration;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.inspection.domain.TiveCardParser;
import ai.motoria.inspection.domain.TiveData;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-lectura-tive-dekra: the card as a PDF with text, a scanned PDF, a photo or a text file. */
class TiveFileExtractorTest {

    private static byte[] resource(String name) throws IOException {
        try (InputStream input = TiveFileExtractorTest.class.getClassLoader().getResourceAsStream("tive/" + name)) {
            return input.readAllBytes();
        }
    }

    /** A PDF with the text of a fixture, one line per row (only Latin-1 characters, as Helvetica allows). */
    static byte[] pdfOf(String text) throws IOException {
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 8);
                stream.beginText();
                stream.newLineAtOffset(30, 760);
                stream.setLeading(11);
                for (String line : text.split("\n")) {
                    stream.showText(line);
                    stream.newLine();
                }
                stream.endText();
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }

    private static String base64(byte[] content) {
        return Base64.getEncoder().encodeToString(content);
    }

    @Test
    void pdfWithTextIsReadByTheRules() throws IOException {
        String text = new String(resource("02-favorable-leves.txt"), StandardCharsets.UTF_8);

        TiveFileExtractor.Extracted extracted = TiveFileExtractor.extract(base64(pdfOf(text)), 8_000_000, 3);
        TiveData data = TiveCardParser.parse(extracted.text());

        assertEquals("application/pdf", extracted.contentType());
        assertTrue(extracted.hasText());
        assertEquals("TVE202", data.plate());
        assertEquals(101275, data.odometerKm());
        assertEquals(2, data.defects().size());
    }

    @Test
    void scannedPdfGivesImagesForTheAi() throws IOException {
        byte[] blank;
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            blank = output.toByteArray();
        }

        TiveFileExtractor.Extracted extracted = TiveFileExtractor.extract(base64(blank), 8_000_000, 3);

        assertFalse(extracted.hasText());
        assertEquals(1, extracted.imagesBase64().size());
    }

    @Test
    void photoGoesToTheAi() throws IOException {
        TiveFileExtractor.Extracted extracted = TiveFileExtractor.extract(base64(resource("06-foto-tive.png")), 8_000_000, 3);

        assertEquals("image/png", extracted.contentType());
        assertNull(extracted.text());
        assertEquals(List.of(base64(resource("06-foto-tive.png"))), extracted.imagesBase64());
    }

    @Test
    void textCopyIsAccepted() throws IOException {
        TiveFileExtractor.Extracted extracted = TiveFileExtractor.extract(base64(resource("01-favorable.txt")), 8_000_000, 3);

        assertEquals("txt", extracted.extension());
        assertTrue(extracted.text().contains("TVE101"));
    }

    @Test
    void limits() {
        assertThrows(InvalidRequestException.class, () -> TiveFileExtractor.extract(" ", 10, 3));
        assertThrows(BusinessRuleException.class, () -> TiveFileExtractor.extract(base64(new byte[20]), 10, 3));
        assertThrows(InvalidRequestException.class, () -> TiveFileExtractor.extract("%%%", 10, 3));
    }
}
