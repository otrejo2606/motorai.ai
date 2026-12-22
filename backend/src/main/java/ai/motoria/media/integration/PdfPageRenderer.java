package ai.motoria.media.integration;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.file.SafePdf;
import ai.motoria.media.exception.MediaErrorCodes;
import jakarta.enterprise.context.ApplicationScoped;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders PDF pages to PNG with Apache PDFBox so the analyst sees images, not the PDF (design D5). The PDF is read
 * through {@link SafePdf} (bounded pages, pixels per page and concurrent renders).
 */
@ApplicationScoped
public class PdfPageRenderer {

    public List<RenderedPage> render(byte[] pdf, int maxPages, float dpi) {
        try (SafePdf document = SafePdf.load(pdf)) {
            int pages = document.readablePages(maxPages);
            List<RenderedPage> rendered = new ArrayList<>(pages);
            for (int index = 0; index < pages; index++) {
                SafePdf.Page page = document.renderPng(index, dpi);
                rendered.add(new RenderedPage(page.pageNumber(), page.png(), page.width(), page.height()));
            }
            return rendered;
        } catch (IOException exception) {
            throw new BusinessRuleException(MediaErrorCodes.MEDIA_PDF_UNREADABLE, "The PDF could not be read");
        }
    }
}
