package ai.motoria.inspection.integration;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit finding H1: the scanned-PDF path of the OBD and TIVE extractors renders a huge page under the pixel limit. */
class HugePagePdfExtractorsTest {

    private static byte[] hugePagePdf() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(new PDRectangle(14400, 14400)));
            document.save(output);
        }
        return output.toByteArray();
    }

    private static void assertBounded(String pngBase64) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(pngBase64)));
        assertTrue((long) image.getWidth() * image.getHeight() <= 25_000_000L, image.getWidth() + "x" + image.getHeight());
    }

    @Test
    void obdReportOfAHugePageIsBounded() throws IOException {
        ObdReportTextExtractor.Extracted extracted = ObdReportTextExtractor.pdf(hugePagePdf(), 30);
        assertEquals(1, extracted.imagesBase64().size());
        assertBounded(extracted.imagesBase64().get(0));
    }

    @Test
    void tiveCardOfAHugePageIsBounded() throws IOException {
        TiveFileExtractor.Extracted extracted = TiveFileExtractor.pdf(hugePagePdf(), 3);
        assertEquals(1, extracted.imagesBase64().size());
        assertBounded(extracted.imagesBase64().get(0));
    }
}
