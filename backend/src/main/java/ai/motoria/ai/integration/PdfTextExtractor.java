package ai.motoria.ai.integration;

import ai.motoria.common.file.SafePdf;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Extracts the text of each page with Apache PDFBox. When the PDF is a scan (little or no text), the pages are
 * rendered as PNG so a vision-capable model can read them (design D4). The PDF is read through {@link SafePdf}
 * (bounded pages, text, pixels per page and concurrent renders).
 */
@ApplicationScoped
public class PdfTextExtractor {

    private static final float IMAGE_DPI = 110f;

    public PdfContent extract(byte[] pdf, int maxPages, int minTextChars) {
        try (SafePdf document = SafePdf.load(pdf)) {
            int pages = document.readablePages(maxPages);
            List<String> texts = new ArrayList<>(pages);
            int totalChars = 0;
            int budget = SafePdf.maxTextChars();
            for (int page = 1; page <= pages; page++) {
                String text = document.text(page, page, budget);
                budget -= text.length();
                texts.add(text);
                totalChars += text.trim().length();
            }
            List<String> images = new ArrayList<>();
            if (totalChars < minTextChars) {
                for (int index = 0; index < pages; index++) {
                    images.add(Base64.getEncoder().encodeToString(document.renderPng(index, IMAGE_DPI).png()));
                }
            }
            return new PdfContent(pages, texts, images);
        } catch (IOException exception) {
            throw new UncheckedIOException("The PDF could not be read", exception);
        }
    }
}
