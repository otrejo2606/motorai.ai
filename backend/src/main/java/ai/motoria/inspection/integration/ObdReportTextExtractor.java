package ai.motoria.inspection.integration;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.inspection.exception.InspectionErrorCodes;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Content of a scanner report of any scanner (add-lectura-obd, design D2): the text of a PDF (PDFBox) or of a text file
 * (CSV, TXT) in UTF-8 or Windows-1252, read then by ObdReportParser; or images for the AI reading: a photo (JPEG, PNG,
 * WEBP, HEIC) of the scanner screen or of a printed report, or the pages of a scanned PDF rendered as PNG.
 */
public final class ObdReportTextExtractor {

    public static final String PDF = "application/pdf";
    public static final String TEXT = "text/plain";
    public static final String CSV = "text/csv";
    /** Pages of a scanned PDF sent to the AI reading. */
    static final int MAX_IMAGE_PAGES = 5;
    private static final float IMAGE_DPI = 110f;

    private ObdReportTextExtractor() {
    }

    /**
     * The decoded file: its bytes, its content type, and its text (null for a photo or a scanned PDF) or the images to
     * read with AI (base64).
     */
    public record Extracted(byte[] content, String contentType, String text, String extension, List<String> imagesBase64) {

        public Extracted(byte[] content, String contentType, String text, String extension) {
            this(content, contentType, text, extension, List.of());
        }

        public boolean hasText() {
            return text != null && !text.isBlank();
        }
    }

    /**
     * @param fileName      name of the uploaded file (only its extension is used), null for pasted text
     * @param contentBase64 the file in base64; null for pasted text
     * @param pasted        text pasted by the workshop; used when there is no file
     */
    public static Extracted extract(String fileName, String contentBase64, String pasted, int maxBytes, int maxPages) {
        if (contentBase64 == null || contentBase64.isBlank()) {
            if (pasted == null || pasted.isBlank()) {
                throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_OBD_REPORT_EMPTY,
                        "Upload the report file or paste its text");
            }
            byte[] bytes = pasted.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > maxBytes) {
                throw tooLarge(maxBytes);
            }
            return new Extracted(bytes, TEXT, pasted, "txt");
        }
        byte[] content;
        try {
            content = Base64.getMimeDecoder().decode(contentBase64);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_OBD_REPORT_UNREADABLE, "Invalid file content");
        }
        if (content.length == 0) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_OBD_REPORT_EMPTY, "The file is empty");
        }
        if (content.length > maxBytes) {
            throw tooLarge(maxBytes);
        }
        if (isPdf(content)) {
            return pdf(content, maxPages);
        }
        String image = imageType(content);
        if (image != null) {
            return new Extracted(content, image, null, image.substring("image/".length()).replace("jpeg", "jpg"),
                    List.of(Base64.getEncoder().encodeToString(content)));
        }
        String text = decodeText(content);
        boolean csv = fileName != null && fileName.toLowerCase(java.util.Locale.ROOT).endsWith(".csv");
        return new Extracted(content, csv ? CSV : TEXT, text, csv ? "csv" : "txt");
    }

    static boolean isPdf(byte[] content) {
        return content.length >= 5 && content[0] == '%' && content[1] == 'P' && content[2] == 'D' && content[3] == 'F'
                && content[4] == '-';
    }

    /** Media type of a photo by its signature; null when it is not one. */
    static String imageType(byte[] content) {
        if (content.length >= 3 && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (content.length >= 8 && (content[0] & 0xFF) == 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G') {
            return "image/png";
        }
        if (content.length >= 12 && content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P') {
            return "image/webp";
        }
        if (content.length >= 12 && content[4] == 'f' && content[5] == 't' && content[6] == 'y' && content[7] == 'p') {
            return "image/heic";
        }
        return null;
    }

    /** Text of a PDF; a scanned PDF (no text) gives the PNG images of its first pages instead. */
    static Extracted pdf(byte[] content, int maxPages) {
        try (PDDocument document = Loader.loadPDF(content)) {
            if (document.isEncrypted()) {
                throw encrypted();
            }
            if (document.getNumberOfPages() > maxPages) {
                throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_OBD_REPORT_TOO_MANY_PAGES,
                        "The PDF has more pages than allowed", List.of(String.valueOf(maxPages)));
            }
            String text = new PDFTextStripper().getText(document);
            if (text != null && !text.isBlank()) {
                return new Extracted(content, PDF, text, "pdf");
            }
            PDFRenderer renderer = new PDFRenderer(document);
            List<String> images = new ArrayList<>();
            for (int page = 0; page < Math.min(document.getNumberOfPages(), MAX_IMAGE_PAGES); page++) {
                BufferedImage image = renderer.renderImageWithDPI(page, IMAGE_DPI, ImageType.RGB);
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                ImageIO.write(image, "png", output);
                images.add(Base64.getEncoder().encodeToString(output.toByteArray()));
            }
            if (images.isEmpty()) {
                throw new BusinessRuleException(InspectionErrorCodes.INSPECTION_OBD_REPORT_NO_TEXT, "The PDF is empty");
            }
            return new Extracted(content, PDF, null, "pdf", List.copyOf(images));
        } catch (InvalidPasswordException exception) {
            throw encrypted();
        } catch (IOException exception) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_OBD_REPORT_UNREADABLE,
                    "The PDF could not be read");
        }
    }

    /** UTF-8 (with or without BOM) when valid, otherwise Windows-1252; binary content is refused. */
    static String decodeText(byte[] content) {
        int controls = 0;
        for (byte value : content) {
            if (value == 0 || (value > 0 && value < 9)) {
                controls++;
            }
        }
        if (controls > content.length / 100 + 1) {
            throw new InvalidRequestException(InspectionErrorCodes.INSPECTION_OBD_REPORT_UNREADABLE,
                    "The file is not a text, CSV or PDF report");
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(content))
                    .toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (CharacterCodingException exception) {
            return new String(content, Charset.forName("windows-1252"));
        }
    }

    private static BusinessRuleException encrypted() {
        return new BusinessRuleException(InspectionErrorCodes.INSPECTION_OBD_REPORT_ENCRYPTED,
                "The PDF is encrypted or protected with a password; export it without protection");
    }

    private static BusinessRuleException tooLarge(int maxBytes) {
        return new BusinessRuleException(InspectionErrorCodes.INSPECTION_OBD_REPORT_TOO_LARGE,
                "The report is larger than allowed", List.of(String.valueOf(maxBytes / (1024 * 1024))));
    }
}
