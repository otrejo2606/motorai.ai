package ai.motoria.inspection.integration;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes an A4 PDF top to bottom with word wrap and page breaks (inspection report and OBD report). Only the Helvetica
 * standard font is used, so characters outside its encoding become "?".
 */
final class PdfWriter {

    static final float MARGIN = 50f;
    static final float WIDTH = PDRectangle.A4.getWidth() - 2 * MARGIN;
    static final float BODY_SIZE = 10f;
    static final float SMALL_SIZE = 8.5f;
    static final float HEADING_SIZE = 12f;
    static final float LEADING = 1.4f;
    static final Color TEXT = new Color(0x13, 0x2C, 0x38);

    private final PDDocument document;
    private final PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private PDPageContentStream stream;
    private float y;

    PdfWriter(PDDocument document) throws IOException {
        this.document = document;
        newPage();
    }

    PDType1Font regular() {
        return regular;
    }

    PDType1Font bold() {
        return bold;
    }

    void heading(String text) throws IOException {
        space();
        line(text, bold, HEADING_SIZE);
    }

    void field(String name, String value) throws IOException {
        paragraph(name + ": " + value);
    }

    void paragraph(String text) throws IOException {
        paragraph(text, regular, BODY_SIZE, TEXT);
    }

    void paragraph(String text, PDType1Font font, float size, Color color) throws IOException {
        for (String line : wrap(encodable(text), font, size, WIDTH)) {
            line(line, font, size, color);
        }
    }

    void space() {
        y -= BODY_SIZE;
    }

    void line(String text, PDType1Font font, float size) throws IOException {
        line(text, font, size, TEXT);
    }

    void line(String text, PDType1Font font, float size, Color color) throws IOException {
        ensure(size * LEADING);
        y -= size * LEADING;
        text(MARGIN, y, text, font, size, color);
    }

    /** Filled band across the page with a bold title (header of the OBD report). */
    void band(String title, String subtitle, Color fill, Color textColor, Color accent) throws IOException {
        float height = 46f;
        ensure(height);
        stream.setNonStrokingColor(fill);
        stream.addRect(MARGIN, y - height, WIDTH, height);
        stream.fill();
        stream.setNonStrokingColor(accent);
        stream.addRect(MARGIN, y - height, 6f, height);
        stream.fill();
        text(MARGIN + 16f, y - 20f, title, bold, 15f, textColor);
        if (subtitle != null) {
            text(MARGIN + 16f, y - 36f, subtitle, regular, 9f, textColor);
        }
        y -= height + 6f;
    }

    /**
     * One row of a table: each cell wraps inside its width; {@code swatch} paints a small square of that color before
     * the text of the cell at {@code swatchColumn} (severity), when not null.
     */
    void row(float[] widths, List<String> cells, PDType1Font font, float size, Color fill, int swatchColumn, Color swatch)
            throws IOException {
        List<List<String>> wrapped = new ArrayList<>();
        int lines = 1;
        for (int index = 0; index < cells.size(); index++) {
            float inner = widths[index] - 6f - (index == swatchColumn && swatch != null ? 10f : 0f);
            List<String> cellLines = wrap(encodable(cells.get(index) == null ? "-" : cells.get(index)), font, size, inner);
            wrapped.add(cellLines);
            lines = Math.max(lines, cellLines.size());
        }
        float height = lines * size * LEADING + 4f;
        ensure(height);
        if (fill != null) {
            stream.setNonStrokingColor(fill);
            stream.addRect(MARGIN, y - height, WIDTH, height);
            stream.fill();
        }
        float x = MARGIN;
        for (int index = 0; index < wrapped.size(); index++) {
            float textX = x + 3f;
            if (index == swatchColumn && swatch != null) {
                stream.setNonStrokingColor(swatch);
                stream.addRect(textX, y - size * LEADING + 1f, 7f, 7f);
                stream.fill();
                textX += 10f;
            }
            float lineY = y;
            for (String text : wrapped.get(index)) {
                lineY -= size * LEADING;
                text(textX, lineY, text, font, size, TEXT);
            }
            x += widths[index];
        }
        y -= height;
        stream.setStrokingColor(new Color(0xD0, 0xD5, 0xDD));
        stream.moveTo(MARGIN, y);
        stream.lineTo(MARGIN + WIDTH, y);
        stream.stroke();
    }

    void close() throws IOException {
        stream.close();
    }

    private void text(float x, float baseline, String text, PDType1Font font, float size, Color color) throws IOException {
        stream.beginText();
        stream.setNonStrokingColor(color);
        stream.setFont(font, size);
        stream.newLineAtOffset(x, baseline);
        stream.showText(encodable(text));
        stream.endText();
    }

    private void ensure(float height) throws IOException {
        if (y - height < MARGIN) {
            newPage();
        }
    }

    private void newPage() throws IOException {
        if (stream != null) {
            stream.close();
        }
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        stream = new PDPageContentStream(document, page);
        y = PDRectangle.A4.getHeight() - MARGIN;
    }

    static List<String> wrap(String text, PDType1Font font, float size, float width) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (font.getStringWidth(candidate) / 1000 * size > width && !current.isEmpty()) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        return lines.isEmpty() ? List.of("") : lines;
    }

    /**
     * Keeps the characters Helvetica can encode (Latin-1 range) and replaces the rest.
     */
    static String encodable(String value) {
        StringBuilder builder = new StringBuilder(value.length());
        for (char character : value.toCharArray()) {
            if (character == 0x00A0 || character == 0x202F) {
                // Locale grouping separators (non-breaking spaces) print as a plain space.
                builder.append(' ');
                continue;
            }
            if (character == 0x2014 || character == 0x2013) {
                builder.append('-');
                continue;
            }
            boolean printable = (character >= 32 && character < 127) || (character >= 160 && character <= 255);
            builder.append(printable ? character : '?');
        }
        return builder.toString();
    }
}
