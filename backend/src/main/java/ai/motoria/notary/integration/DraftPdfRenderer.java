package ai.motoria.notary.integration;

import ai.motoria.notary.domain.DeedText;
import jakarta.enterprise.context.ApplicationScoped;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * PDF of one version of the draft (add-modulo-notarios D8): A4, serif, every page marked «BORRADOR – no es la
 * escritura» in the header, across the page and in the footer, with the file number and the version. Only the standard
 * Times fonts are used; characters outside their encoding are replaced.
 */
@ApplicationScoped
public class DraftPdfRenderer {

    public static final String WATERMARK = "BORRADOR – no es la escritura";

    private static final float MARGIN = 64f;
    private static final float WIDTH = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private static final float BODY = 11f;
    private static final float LEADING = 1.5f;
    private static final Color INK = new Color(0x13, 0x2C, 0x38);
    private static final Color MUTED = new Color(0x5E, 0x6B, 0x72);
    private static final Color MARK = new Color(0xB2, 0x6B, 0x00);

    public byte[] render(String caseNumber, int version, String body) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDDocumentInformation info = document.getDocumentInformation();
            info.setTitle("Borrador de escritura " + caseNumber + " v" + version);
            info.setProducer("Motoria");
            Writer writer = new Writer(document, caseNumber, version);
            for (DeedText.Block block : DeedText.blocks(body)) {
                writer.block(block);
            }
            writer.finish();
            // A fixed /ID (from the content) keeps the bytes, and so the SHA-256, the same on every render.
            byte[] id = Arrays.copyOf(MessageDigest.getInstance("SHA-256")
                    .digest((caseNumber + "|" + version + "|" + body).getBytes(StandardCharsets.UTF_8)), 16);
            COSArray ids = new COSArray();
            ids.add(new COSString(id));
            ids.add(new COSString(id));
            document.getDocument().getTrailer().setItem(COSName.ID, ids);
            document.save(out, CompressParameters.NO_COMPRESSION);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static final class Writer {
        private final PDDocument document;
        private final String caseNumber;
        private final int version;
        private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
        private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.TIMES_BOLD);
        private final PDFont italic = new PDType1Font(Standard14Fonts.FontName.TIMES_ITALIC);
        private final PDFont boldItalic = new PDType1Font(Standard14Fonts.FontName.TIMES_BOLD_ITALIC);
        private final PDFont sans = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        private final List<PDPage> pages = new ArrayList<>();
        private PDPageContentStream stream;
        private float y;

        Writer(PDDocument document, String caseNumber, int version) throws IOException {
            this.document = document;
            this.caseNumber = caseNumber;
            this.version = version;
            newPage();
        }

        void block(DeedText.Block block) throws IOException {
            switch (block.kind()) {
                case SPACE -> y -= BODY * 0.6f;
                case HEADING -> line(List.of(new DeedText.Span(block.text().replace("*", ""), true, false)), 14f, true);
                case SUBHEADING -> line(List.of(new DeedText.Span(block.text().replace("*", ""), true, false)), 12f,
                        false);
                case ITEM -> {
                    List<DeedText.Span> spans = new ArrayList<>();
                    spans.add(new DeedText.Span("•  ", false, false));
                    spans.addAll(DeedText.spans(block.text()));
                    line(spans, BODY, false);
                }
                case PARAGRAPH -> line(DeedText.spans(block.text()), BODY, false);
            }
        }

        /** Word wrap across spans with mixed fonts, justified to the left. */
        private void line(List<DeedText.Span> spans, float size, boolean centered) throws IOException {
            List<List<Word>> lines = new ArrayList<>();
            List<Word> current = new ArrayList<>();
            float width = 0;
            for (DeedText.Span span : spans) {
                PDFont font = font(span);
                for (String piece : span.text().split("(?<= )")) {
                    String text = encodable(font, piece);
                    if (text.isEmpty()) {
                        continue;
                    }
                    float pieceWidth = font.getStringWidth(text) / 1000 * size;
                    if (width + pieceWidth > WIDTH && !current.isEmpty()) {
                        lines.add(current);
                        current = new ArrayList<>();
                        width = 0;
                    }
                    current.add(new Word(text, font, pieceWidth));
                    width += pieceWidth;
                }
            }
            if (!current.isEmpty()) {
                lines.add(current);
            }
            for (List<Word> words : lines) {
                ensure(size * LEADING);
                y -= size * LEADING;
                float total = (float) words.stream().mapToDouble(Word::width).sum();
                float x = centered ? MARGIN + (WIDTH - total) / 2 : MARGIN;
                for (Word word : words) {
                    text(x, y, word.text(), word.font(), size, INK);
                    x += word.width();
                }
            }
            y -= size * 0.35f;
        }

        private PDFont font(DeedText.Span span) {
            if (span.bold() && span.italic()) {
                return boldItalic;
            }
            return span.bold() ? bold : span.italic() ? italic : regular;
        }

        private void text(float x, float baseline, String text, PDFont font, float size, Color color)
                throws IOException {
            stream.beginText();
            stream.setNonStrokingColor(color);
            stream.setFont(font, size);
            stream.newLineAtOffset(x, baseline);
            stream.showText(text);
            stream.endText();
        }

        private void ensure(float height) throws IOException {
            if (y - height < MARGIN + 24) {
                newPage();
            }
        }

        private void newPage() throws IOException {
            if (stream != null) {
                stream.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            pages.add(page);
            stream = new PDPageContentStream(document, page);
            watermark(page);
            float top = PDRectangle.A4.getHeight() - 36;
            text(MARGIN, top, encodable(sans, WATERMARK.toUpperCase()), sans, 8.5f, MARK);
            String right = encodable(regular, "Expediente " + caseNumber + " · Versión " + version);
            float rightWidth = regular.getStringWidth(right) / 1000 * 8.5f;
            text(MARGIN + WIDTH - rightWidth, top, right, regular, 8.5f, MUTED);
            y = PDRectangle.A4.getHeight() - MARGIN;
        }

        private void watermark(PDPage page) throws IOException {
            PDExtendedGraphicsState state = new PDExtendedGraphicsState();
            state.setNonStrokingAlphaConstant(0.07f);
            stream.saveGraphicsState();
            stream.setGraphicsStateParameters(state);
            stream.beginText();
            stream.setNonStrokingColor(INK);
            stream.setFont(sans, 46f);
            stream.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(40), 110, 210));
            stream.showText(encodable(sans, "BORRADOR"));
            stream.endText();
            stream.restoreGraphicsState();
        }

        void finish() throws IOException {
            stream.close();
            int total = pages.size();
            for (int index = 0; index < total; index++) {
                try (PDPageContentStream footer = new PDPageContentStream(document, pages.get(index),
                        PDPageContentStream.AppendMode.APPEND, true)) {
                    String text = encodable(regular, WATERMARK + ". Aceptar este borrador no es firmar la escritura: "
                            + "la escritura se firma ante la notaría. Página " + (index + 1) + " de " + total + ".");
                    footer.beginText();
                    footer.setNonStrokingColor(MUTED);
                    footer.setFont(regular, 8f);
                    footer.newLineAtOffset(MARGIN, 36);
                    footer.showText(text);
                    footer.endText();
                }
            }
        }

        private record Word(String text, PDFont font, float width) {
        }
    }

    /** Keeps what the font can encode: ₡ becomes «¢», other unknown characters «?». */
    static String encodable(PDFont font, String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            String candidate = character == '₡' ? "¢" : character == '\u00A0' || character == '\u202F' ? " "
                    : String.valueOf(character);
            try {
                font.encode(candidate);
                builder.append(candidate);
            } catch (IOException | IllegalArgumentException exception) {
                builder.append('?');
            }
        }
        return builder.toString();
    }
}
