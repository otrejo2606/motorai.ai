package ai.motoria.common.file;

import ai.motoria.common.exception.DependencyUnavailableException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit finding H1: a tiny PDF with a 200 x 200 inch page must not exhaust the heap when rendered. */
class SafePdfTest {

    /** The proof of concept of the audit: one empty page of 14400 x 14400 points (the PDF maximum), about 519 bytes. */
    static byte[] hugePagePdf() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage(new PDRectangle(14400, 14400)));
            document.save(output);
        }
        return output.toByteArray();
    }

    private static byte[] pdf(PDRectangle size, String... lines) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (PDDocument document = new PDDocument()) {
            for (String line : lines) {
                PDPage page = new PDPage(size);
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                    content.newLineAtOffset(20, size.getHeight() - 30);
                    content.showText(line);
                    content.endText();
                }
            }
            document.save(output);
        }
        return output.toByteArray();
    }

    @Test
    void hugePageIsRenderedUnderThePixelLimit() throws IOException {
        byte[] pdf = hugePagePdf();
        assertTrue(pdf.length < 1024, "the proof of concept is a tiny file: " + pdf.length);

        try (SafePdf document = SafePdf.load(pdf)) {
            SafePdf.Page page = document.renderPng(0, 110f);
            assertTrue((long) page.width() * page.height() <= SafePdf.maxPixelsPerPage(),
                    page.width() + "x" + page.height());
            assertTrue(page.width() > 4000, "the scale is reduced, not the page refused: " + page.width());
        }
    }

    @Test
    void hugePageDoesNotExhaustASmallHeap() throws Exception {
        // Before the fix the extractors rendered this page at 22000 x 22000 px (about 1.9 GB) and ran out of memory.
        assertTrue(runProbe("raw").startsWith("OOM"), "the unbounded render must fail with a small heap");
        String result = runProbe("safe");
        assertTrue(result.startsWith("OK "), result);
    }

    private static String runProbe(String mode) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        ProcessBuilder builder = new ProcessBuilder(java, "-Xmx256m", "-Djava.awt.headless=true",
                "-cp", System.getProperty("java.class.path"), HugePagePdfProbe.class.getName(), mode);
        builder.redirectErrorStream(true);
        builder.redirectInput(ProcessBuilder.Redirect.from(new File(isWindows() ? "NUL" : "/dev/null")));
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(process.waitFor(120, TimeUnit.SECONDS), "the probe did not finish");
        return output.lines().filter(line -> line.startsWith("OK") || line.startsWith("OOM")).findFirst().orElse(output);
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    @Test
    void normalPageKeepsTheRequestedDpi() throws IOException {
        try (SafePdf document = SafePdf.load(pdf(PDRectangle.LETTER, "Hola"))) {
            SafePdf.Page page = document.renderPng(0, 72f);
            assertEquals(612, page.width());
            assertEquals(792, page.height());
        }
    }

    @Test
    void absurdPagesAreRefusedWithAClearError() {
        assertThrows(SafePdf.PageRejected.class, () -> SafePdf.renderScale(new PDRectangle(0, 100), 110f, 25_000_000));
        assertThrows(SafePdf.PageRejected.class,
                () -> SafePdf.renderScale(new PDRectangle(Float.NaN, 100), 110f, 25_000_000));
        // So elongated that, under the pixel limit, the short side would be a few pixels.
        assertThrows(SafePdf.PageRejected.class,
                () -> SafePdf.renderScale(new PDRectangle(14_000_000f, 1f), 110f, 25_000_000));
    }

    @Test
    void pagesBeyondTheDocumentAreRefused() throws IOException {
        try (SafePdf document = SafePdf.load(pdf(PDRectangle.A6, "uno"))) {
            assertThrows(SafePdf.PageRejected.class, () -> document.renderPng(1, 72f));
            assertEquals(1, document.readablePages(10));
            assertEquals(0, document.readablePages(0));
        }
    }

    @Test
    void textIsCutAtTheLimit() throws IOException {
        String line = "A".repeat(80);
        try (SafePdf document = SafePdf.load(pdf(PDRectangle.A4, line, line, line))) {
            assertTrue(document.text(10).contains(line));
            String cut = document.text(1, 3, 100);
            assertTrue(cut.length() <= 100, String.valueOf(cut.length()));
            assertTrue(cut.contains(line), "the pages before the limit are kept");
        }
    }

    @Test
    void busyRendererRefusesInsteadOfQueueingForever() throws Exception {
        java.util.concurrent.Semaphore semaphore = new java.util.concurrent.Semaphore(1);
        try (FileLimits.Permit first = FileLimits.acquire(semaphore, java.time.Duration.ofMillis(10))) {
            DependencyUnavailableException busy = assertThrows(DependencyUnavailableException.class,
                    () -> FileLimits.acquire(semaphore, java.time.Duration.ofMillis(10)));
            assertEquals("FILE_PROCESSING_BUSY", busy.getCode());
        }
        try (FileLimits.Permit again = FileLimits.acquire(semaphore, java.time.Duration.ofMillis(10))) {
            assertEquals(0, semaphore.availablePermits());
        }
    }
}
