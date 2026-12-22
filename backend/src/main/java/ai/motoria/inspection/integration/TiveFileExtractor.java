package ai.motoria.inspection.integration;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.file.SafePdf;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Content of a TIVE card uploaded by the seller (add-lectura-tive-dekra, design D2): the text of a PDF (PDFBox) or of a
 * text file (an OCR copy), read then by TiveCardParser; or the images for the AI reading: a photo (JPEG, PNG, WEBP,
 * HEIC) or the pages of a scanned PDF rendered as PNG. Same signatures as the scanner reports of add-lectura-obd.
 */
public final class TiveFileExtractor {

    private static final float IMAGE_DPI = 130f;

    private TiveFileExtractor() {
    }

    /** @param text null for a photo or a scanned PDF, which go to the AI reading through {@code imagesBase64} */
    public record Extracted(byte[] content, String contentType, String text, String extension, List<String> imagesBase64) {

        public boolean hasText() {
            return text != null && !text.isBlank();
        }
    }

    public static Extracted extract(String contentBase64, int maxBytes, int maxPages) {
        if (contentBase64 == null || contentBase64.isBlank()) {
            throw new InvalidRequestException(InspectionErrorCodes.TIVE_FILE_EMPTY, "Upload the photo or PDF of the card");
        }
        byte[] content;
        try {
            content = Base64.getMimeDecoder().decode(contentBase64);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(InspectionErrorCodes.TIVE_FILE_UNREADABLE, "Invalid file content");
        }
        if (content.length == 0) {
            throw new InvalidRequestException(InspectionErrorCodes.TIVE_FILE_EMPTY, "The file is empty");
        }
        if (content.length > maxBytes) {
            throw new BusinessRuleException(InspectionErrorCodes.TIVE_FILE_TOO_LARGE, "The file is larger than allowed",
                    List.of(String.valueOf(maxBytes / (1024 * 1024))));
        }
        if (ObdReportTextExtractor.isPdf(content)) {
            return pdf(content, maxPages);
        }
        String image = ObdReportTextExtractor.imageType(content);
        if (image != null) {
            return new Extracted(content, image, null, image.substring("image/".length()).replace("jpeg", "jpg"),
                    List.of(Base64.getEncoder().encodeToString(content)));
        }
        String text;
        try {
            text = ObdReportTextExtractor.decodeText(content);
        } catch (InvalidRequestException exception) {
            throw new InvalidRequestException(InspectionErrorCodes.TIVE_FILE_UNREADABLE,
                    "The file is not a photo, a PDF or a text of the card");
        }
        return new Extracted(content, ObdReportTextExtractor.TEXT, text, "txt", List.of());
    }

    static Extracted pdf(byte[] content, int maxPages) {
        try (SafePdf document = SafePdf.load(content)) {
            if (document.isEncrypted()) {
                throw encrypted();
            }
            if (document.pageCount() > maxPages) {
                throw new BusinessRuleException(InspectionErrorCodes.TIVE_FILE_TOO_MANY_PAGES,
                        "The PDF has more pages than allowed", List.of(String.valueOf(maxPages)));
            }
            String text = document.text(maxPages);
            if (text != null && !text.isBlank()) {
                return new Extracted(content, ObdReportTextExtractor.PDF, text, "pdf", List.of());
            }
            List<String> images = new ArrayList<>();
            for (int page = 0; page < document.readablePages(maxPages); page++) {
                images.add(Base64.getEncoder().encodeToString(document.renderPng(page, IMAGE_DPI).png()));
            }
            if (images.isEmpty()) {
                throw new BusinessRuleException(InspectionErrorCodes.TIVE_FILE_UNREADABLE, "The PDF is empty");
            }
            return new Extracted(content, ObdReportTextExtractor.PDF, null, "pdf", List.copyOf(images));
        } catch (InvalidPasswordException exception) {
            throw encrypted();
        } catch (IOException exception) {
            throw new InvalidRequestException(InspectionErrorCodes.TIVE_FILE_UNREADABLE, "The PDF could not be read");
        }
    }

    private static BusinessRuleException encrypted() {
        return new BusinessRuleException(InspectionErrorCodes.TIVE_FILE_ENCRYPTED,
                "The PDF is protected with a password; upload it without protection or a photo of the card");
    }
}
