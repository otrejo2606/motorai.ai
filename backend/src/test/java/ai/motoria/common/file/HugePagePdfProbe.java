package ai.motoria.common.file;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;

/**
 * Run in a separate JVM with a small heap by {@link SafePdfTest}: renders the first page of the 519-byte PDF of the
 * audit (H1) and prints {@code OK width height} or {@code OOM}. With {@code raw} it renders as the extractors did before.
 */
public final class HugePagePdfProbe {

    private HugePagePdfProbe() {
    }

    public static void main(String[] arguments) throws Exception {
        byte[] pdf = SafePdfTest.hugePagePdf();
        try {
            int width;
            int height;
            if (arguments.length > 0 && "raw".equals(arguments[0])) {
                try (var document = Loader.loadPDF(pdf)) {
                    var image = new PDFRenderer(document).renderImageWithDPI(0, 110f, ImageType.RGB);
                    width = image.getWidth();
                    height = image.getHeight();
                }
            } else {
                try (SafePdf document = SafePdf.load(pdf)) {
                    SafePdf.Page page = document.renderPng(0, 110f);
                    width = page.width();
                    height = page.height();
                }
            }
            System.out.println("OK " + width + " " + height);
        } catch (OutOfMemoryError error) {
            System.out.println("OOM");
        }
    }
}
