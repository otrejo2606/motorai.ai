package ai.motoria.notary.dto;

import ai.motoria.notary.domain.NotaryDocumentType;

import java.time.Instant;
import java.util.List;

/**
 * Images to look at one document: the PDF pages rendered by the server (design D5 of add-mvp-placa-publicacion: PDFs
 * are never rendered in the browser) or the image itself. The URLs are short-lived and every read is logged.
 * Media renders at most {@code maxPages} pages (motoria.media.pdf.max-pages) and does not keep the total of the PDF, so
 * {@code pageLimitReached} only says that the document may have more pages than shown (design D5).
 */
public record NotaryDocumentViewResponse(
        NotaryDocumentType type,
        String contentType,
        List<Page> pages,
        int maxPages,
        boolean pageLimitReached) {

    public record Page(int page, String imageUrl, Instant expiresAt) {
    }
}
