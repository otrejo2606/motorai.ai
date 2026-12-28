package ai.motoria.common.file;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.time.Duration;
import java.util.concurrent.Semaphore;

/**
 * Untrusted PDFs (uploaded by users) read with bounded resources. Every module that opens a PDF goes through here:
 * <ul>
 *     <li>the document is loaded with a temp-file stream cache, so decoded streams do not pile up in the heap;</li>
 *     <li>at most {@code motoria.files.pdf.max-pages} pages are read or rendered;</li>
 *     <li>a page is rendered at the requested DPI only while it stays under {@code motoria.files.pdf.max-pixels-per-page}
 *     (computed from its CropBox, which PDFBox uses for the bitmap); otherwise the scale is reduced, and a page that
 *     would not even give a usable image (degenerate or absurd box) is refused with {@link PageRejected};</li>
 *     <li>at most {@code motoria.files.pdf.max-concurrent-renders} pages are rendered at once in the process; a request
 *     waits {@code motoria.files.pdf.render-wait} for its turn and is then refused with {@code FILE_PROCESSING_BUSY};</li>
 *     <li>the extracted text stops at {@code motoria.files.pdf.max-text-chars} characters.</li>
 * </ul>
 */
public final class SafePdf implements AutoCloseable {

    /** A page whose size gives no usable image even after reducing the scale. */
    public static final class PageRejected extends IOException {

        public PageRejected(String message) {
            super(message);
        }
    }

    /** A rendered page: PNG bytes and its size in pixels. */
    public record Page(int pageNumber, byte[] png, int width, int height) {
    }

    /** Shortest side, in pixels, below which a rendered page is useless (extremely elongated box). */
    static final int MIN_SIDE_PX = 16;

    private static final int MAX_PAGES = (int) FileLimits.longValue("motoria.files.pdf.max-pages", 50);
    private static final long MAX_PIXELS_PER_PAGE = FileLimits.longValue("motoria.files.pdf.max-pixels-per-page", 25_000_000L);
    private static final int MAX_TEXT_CHARS = (int) FileLimits.longValue("motoria.files.pdf.max-text-chars", 500_000);
    private static final Duration RENDER_WAIT = FileLimits.durationValue("motoria.files.pdf.render-wait", Duration.ofSeconds(20));
    private static final Semaphore RENDERS = new Semaphore(
            (int) Math.max(1, FileLimits.longValue("motoria.files.pdf.max-concurrent-renders", 2)), true);

    private final PDDocument document;
    private PDFRenderer renderer;

    private SafePdf(PDDocument document) {
        this.document = document;
    }

    /**
     * Opens a PDF with an empty password; an encrypted one with a user password fails with PDFBox's
     * {@code InvalidPasswordException}, any other damage with an {@link IOException}.
     */
    public static SafePdf load(byte[] content) throws IOException {
        return new SafePdf(Loader.loadPDF(content, "", null, null, IOUtils.createTempFileOnlyStreamCache()));
    }

    public static int maxPages() {
        return MAX_PAGES;
    }

    public static long maxPixelsPerPage() {
        return MAX_PIXELS_PER_PAGE;
    }

    public static int maxTextChars() {
        return MAX_TEXT_CHARS;
    }

    public boolean isEncrypted() {
        return document.isEncrypted();
    }

    public int pageCount() {
        return document.getNumberOfPages();
    }

    /** Pages that may be read or rendered: the smaller of the document's, the caller's and the global limit. */
    public int readablePages(int callerLimit) {
        return Math.max(0, Math.min(pageCount(), Math.min(callerLimit, MAX_PAGES)));
    }

    /** Text of the first {@code maxPages} pages (bounded by the global limits); cut at the text limit. */
    public String text(int maxPages) throws IOException {
        int pages = readablePages(maxPages);
        return pages == 0 ? "" : text(1, pages, MAX_TEXT_CHARS);
    }

    /**
     * Text of the pages {@code firstPage..lastPage} (1-based), at most {@code maxChars} characters: the glyphs are
     * counted while the page is parsed, so a content stream that expands into millions of glyphs stops early.
     */
    public String text(int firstPage, int lastPage, int maxChars) throws IOException {
        int last = Math.min(lastPage, readablePages(lastPage));
        if (firstPage > last || maxChars <= 0) {
            return "";
        }
        StringWriter output = new StringWriter();
        BoundedStripper stripper = new BoundedStripper(Math.min(maxChars, MAX_TEXT_CHARS));
        stripper.setStartPage(firstPage);
        stripper.setEndPage(last);
        try {
            stripper.writeText(document, output);
        } catch (BoundedStripper.LimitReached limitReached) {
            // The pages written before the limit are kept; the rest is dropped.
        }
        String text = output.toString();
        int limit = Math.min(maxChars, MAX_TEXT_CHARS);
        return text.length() > limit ? text.substring(0, limit) : text;
    }

    /**
     * Renders a page (0-based) as RGB PNG at {@code dpi}, or at the lower scale that keeps it under the pixel limit.
     */
    public Page renderPng(int pageIndex, float dpi) throws IOException {
        if (pageIndex < 0 || pageIndex >= readablePages(pageIndex + 1)) {
            throw new PageRejected("The page is beyond the pages that may be rendered");
        }
        PDPage page = document.getPage(pageIndex);
        float scale = renderScale(page.getCropBox(), dpi, MAX_PIXELS_PER_PAGE);
        try (FileLimits.Permit ignored = FileLimits.acquire(RENDERS, RENDER_WAIT)) {
            BufferedImage image = renderer().renderImage(pageIndex, scale, ImageType.RGB);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(image, "png", output);
            return new Page(pageIndex + 1, output.toByteArray(), image.getWidth(), image.getHeight());
        }
    }

    /**
     * Scale (pixels per point) to render a box at {@code dpi} without passing {@code maxPixels}; refuses a degenerate
     * box or one so elongated that its short side would be under {@link #MIN_SIDE_PX}.
     */
    static float renderScale(PDRectangle box, float dpi, long maxPixels) throws PageRejected {
        if (box == null) {
            throw new PageRejected("The page has no size");
        }
        double width = box.getWidth();
        double height = box.getHeight();
        if (!Double.isFinite(width) || !Double.isFinite(height) || width <= 0 || height <= 0
                || !Float.isFinite(dpi) || dpi <= 0) {
            throw new PageRejected("The page has an invalid size");
        }
        double scale = dpi / 72.0;
        double area = width * height;
        if (area * scale * scale > maxPixels) {
            // A small margin keeps PDFBox's rounding of each side under the limit.
            scale = Math.sqrt(maxPixels / area) * 0.999;
        }
        if (Math.floor(width * scale) < MIN_SIDE_PX || Math.floor(height * scale) < MIN_SIDE_PX) {
            throw new PageRejected("The page size is out of proportion and cannot be rendered");
        }
        return (float) scale;
    }

    private PDFRenderer renderer() {
        if (renderer == null) {
            renderer = new PDFRenderer(document);
            // Embedded images larger than the output are read subsampled instead of at their full resolution.
            renderer.setSubsamplingAllowed(true);
        }
        return renderer;
    }

    @Override
    public void close() throws IOException {
        document.close();
    }

    /** Counts the glyphs as they are parsed and stops the extraction once the limit is passed. */
    private static final class BoundedStripper extends PDFTextStripper {

        private static final class LimitReached extends RuntimeException {

            LimitReached() {
                super(null, null, false, false);
            }
        }

        private final long limit;
        private long characters;

        BoundedStripper(int maxChars) {
            this.limit = maxChars;
        }

        @Override
        protected void processTextPosition(TextPosition text) {
            String unicode = text.getUnicode();
            characters += unicode == null ? 1 : unicode.length();
            if (characters > limit) {
                throw new LimitReached();
            }
            super.processTextPosition(text);
        }
    }
}
