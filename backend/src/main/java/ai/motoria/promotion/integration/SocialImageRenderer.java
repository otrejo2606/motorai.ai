package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialAspect;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Draws the images of a social post with Java2D (add-promocion-redes, design D3): a cover with the price and the key
 * facts, the other photos with the brand bar, and a closing card with the details and where to see the car. The font
 * is bundled (Plus Jakarta Sans, SIL Open Font License) so the result does not depend on the fonts of the server.
 */
public final class SocialImageRenderer {

    private static final Color INK = new Color(7, 12, 26);
    private static final Color INK_2 = new Color(16, 26, 58);
    private static final Color BRAND = new Color(37, 70, 232);
    private static final Color BRAND_LIGHT = new Color(79, 107, 255);
    private static final Color ACCENT = new Color(255, 122, 61);
    private static final Color SUCCESS = new Color(5, 119, 90);
    private static final Color MUTED = new Color(201, 211, 238);
    private static final int MAX_PHOTO_PIXELS = 40_000_000;

    private static final Font BOLD = load("/promotion/fonts/PlusJakartaSans-ExtraBold.ttf");
    private static final Font MEDIUM = load("/promotion/fonts/PlusJakartaSans-Medium.ttf");

    /**
     * What the images show; texts are already in Spanish and formatted.
     *
     * @param facts       short facts for the cover chips (year, kilometres, transmission, province)
     * @param details     label and value pairs for the closing card
     * @param certification label of a valid certificate, or null
     * @param linkText    where to see the listing (portal host and path)
     */
    public record Content(String title, String price, List<String> facts, List<String[]> details, String certification,
                          boolean featured, String linkText) {
    }

    private SocialImageRenderer() {
    }

    /**
     * @param photos JPEG or PNG bytes; the first one is the cover. Undecodable photos are skipped.
     * @return JPEG images in carousel order: cover, other photos, closing card
     */
    public static List<byte[]> render(Content content, List<byte[]> photos, SocialAspect aspect) {
        Objects.requireNonNull(content);
        List<BufferedImage> decoded = new ArrayList<>();
        for (byte[] photo : photos) {
            BufferedImage image = decode(photo);
            if (image != null) {
                decoded.add(image);
            }
        }
        if (decoded.isEmpty()) {
            throw new IllegalArgumentException("The listing has no usable photo");
        }
        int total = decoded.size() + 1;
        List<byte[]> slides = new ArrayList<>();
        slides.add(jpeg(cover(content, decoded.get(0), aspect)));
        for (int index = 1; index < decoded.size(); index++) {
            slides.add(jpeg(photoSlide(content, decoded.get(index), aspect, index + 1, total)));
        }
        slides.add(jpeg(closing(content, aspect)));
        return slides;
    }

    /**
     * A weekly roundup carousel (add-captacion-mercado D9): a title card listing the vehicles, the cover of each one and
     * a closing call to action. Items whose photo cannot be decoded are listed but get no cover slide.
     */
    public static List<byte[]> renderRoundup(String heading, String subtitle, List<Content> items, List<byte[]> covers,
                                             SocialAspect aspect, String linkText) {
        if (items.isEmpty()) {
            throw new IllegalArgumentException("A roundup needs listings");
        }
        List<byte[]> slides = new ArrayList<>();
        slides.add(jpeg(roundupTitle(heading, subtitle, items, aspect)));
        for (int index = 0; index < items.size(); index++) {
            BufferedImage photo = index < covers.size() && covers.get(index) != null ? decode(covers.get(index)) : null;
            if (photo != null) {
                slides.add(jpeg(cover(items.get(index), photo, aspect)));
            }
        }
        slides.add(jpeg(roundupClosing(aspect, linkText)));
        return slides;
    }

    static BufferedImage roundupTitle(String heading, String subtitle, List<Content> items, SocialAspect aspect) {
        int width = aspect.width();
        int height = aspect.height();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(canvas);
        g.setPaint(new GradientPaint(0, 0, INK_2, width, height, INK));
        g.fillRect(0, 0, width, height);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        g.setPaint(new GradientPaint(0, height, ACCENT, width / 2f, height / 2f, new Color(255, 122, 61, 0)));
        g.fillOval(-width / 3, height / 2, width, height);
        g.setComposite(AlphaComposite.SrcOver);
        brand(g, 64, 64);
        int x = 72;
        int y = 250;
        g.setColor(Color.WHITE);
        g.setFont(BOLD.deriveFont(76f));
        for (String line : wrap(g.getFontMetrics(), heading, width - 2 * x, 3)) {
            g.drawString(line, x, y);
            y += 88;
        }
        if (subtitle != null && !subtitle.isBlank()) {
            g.setFont(MEDIUM.deriveFont(36f));
            g.setColor(MUTED);
            for (String line : wrap(g.getFontMetrics(), subtitle, width - 2 * x, 2)) {
                g.drawString(line, x, y + 8);
                y += 48;
            }
        }
        y += 50;
        int rowHeight = 112;
        int available = (height - 80 - y) / rowHeight;
        int rows = Math.max(0, Math.min(items.size(), available));
        for (int index = 0; index < rows; index++) {
            Content item = items.get(index);
            g.setColor(new Color(255, 255, 255, 18));
            g.fill(new RoundRectangle2D.Float(x - 8, y, width - 2 * x + 16, rowHeight - 16, 32, 32));
            g.setPaint(new GradientPaint(x, y, BRAND_LIGHT, x + 64, y + 64, BRAND));
            g.fillOval(x + 16, y + 16, 64, 64);
            g.setColor(Color.WHITE);
            g.setFont(BOLD.deriveFont(34f));
            String number = String.valueOf(index + 1);
            g.drawString(number, x + 48 - g.getFontMetrics().stringWidth(number) / 2, y + 60);
            g.setFont(BOLD.deriveFont(36f));
            FontMetrics metrics = g.getFontMetrics();
            int priceWidth = metrics.stringWidth(item.price());
            g.drawString(ellipsize(metrics, item.title(), width - 2 * x - 140 - priceWidth - 24), x + 100, y + 60);
            g.setColor(new Color(159, 178, 255));
            g.drawString(item.price(), width - x - 20 - priceWidth, y + 60);
            y += rowHeight;
        }
        g.dispose();
        return canvas;
    }

    static BufferedImage roundupClosing(SocialAspect aspect, String linkText) {
        int width = aspect.width();
        int height = aspect.height();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(canvas);
        g.setPaint(new GradientPaint(0, 0, INK_2, width, height, INK));
        g.fillRect(0, 0, width, height);
        brand(g, 64, 64);
        int x = 72;
        g.setColor(Color.WHITE);
        g.setFont(BOLD.deriveFont(64f));
        int y = height / 2 - 120;
        for (String line : wrap(g.getFontMetrics(), "Encuentre el suyo en Motoria", width - 2 * x, 2)) {
            g.drawString(line, x, y);
            y += 76;
        }
        g.setFont(MEDIUM.deriveFont(34f));
        g.setColor(MUTED);
        g.drawString("Vendedores verificados · Placa consultada", x, y + 10);
        int ctaHeight = 132;
        int ctaY = height - 96 - ctaHeight;
        g.setPaint(new GradientPaint(x, ctaY, BRAND_LIGHT, width - x, ctaY + ctaHeight, BRAND));
        g.fill(new RoundRectangle2D.Float(x - 8, ctaY, width - 2 * x + 16, ctaHeight, 40, 40));
        g.setColor(Color.WHITE);
        g.setFont(BOLD.deriveFont(44f));
        g.drawString("Ver todos", x + 32, ctaY + 62);
        g.setFont(MEDIUM.deriveFont(30f));
        g.setColor(new Color(226, 232, 255));
        g.drawString(ellipsize(g.getFontMetrics(), linkText, width - 2 * x - 64), x + 32, ctaY + 106);
        g.dispose();
        return canvas;
    }

    // ---------- Slides ----------

    static BufferedImage cover(Content content, BufferedImage photo, SocialAspect aspect) {
        int width = aspect.width();
        int height = aspect.height();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(canvas);
        drawCover(g, photo, 0, 0, width, height);
        // Darken the top and the bottom so the texts read on any photo.
        g.setPaint(new GradientPaint(0, 0, new Color(7, 12, 26, 170), 0, 260, new Color(7, 12, 26, 0)));
        g.fillRect(0, 0, width, 260);
        int fadeTop = (int) (height * 0.48);
        g.setPaint(new GradientPaint(0, fadeTop, new Color(7, 12, 26, 0), 0, height, new Color(7, 12, 26, 245)));
        g.fillRect(0, fadeTop, width, height - fadeTop);

        brand(g, 56, 52);
        if (content.featured()) {
            pill(g, "DESTACADO", width - 56, 58, ACCENT, INK, 30, true);
        }

        int x = 64;
        int y = height - 72;
        // Chips with the key facts, bottom up.
        y = chips(g, content.facts(), x, y, width - 2 * x);
        if (content.certification() != null) {
            y -= 18;
            pill(g, content.certification(), x, y - 58, SUCCESS, Color.WHITE, 30, false);
            y -= 58;
        }
        y -= 26;
        g.setFont(BOLD.deriveFont(96f));
        g.setColor(Color.WHITE);
        g.drawString(content.price(), x, y);
        y -= 110;
        g.setFont(BOLD.deriveFont(56f));
        List<String> titleLines = wrap(g.getFontMetrics(), content.title(), width - 2 * x, 2);
        for (int index = titleLines.size() - 1; index >= 0; index--) {
            g.drawString(titleLines.get(index), x, y);
            y -= 66;
        }
        g.dispose();
        return canvas;
    }

    static BufferedImage photoSlide(Content content, BufferedImage photo, SocialAspect aspect, int number, int total) {
        int width = aspect.width();
        int height = aspect.height();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(canvas);
        drawCover(g, photo, 0, 0, width, height);
        int bar = 150;
        g.setPaint(new GradientPaint(0, height - bar - 120, new Color(7, 12, 26, 0), 0, height, new Color(7, 12, 26, 235)));
        g.fillRect(0, height - bar - 120, width, bar + 120);
        brand(g, 56, height - 112);
        g.setFont(MEDIUM.deriveFont(32f));
        g.setColor(MUTED);
        String counter = number + "/" + total;
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(counter, width - 56 - metrics.stringWidth(counter), height - 66);
        g.dispose();
        return canvas;
    }

    static BufferedImage closing(Content content, SocialAspect aspect) {
        int width = aspect.width();
        int height = aspect.height();
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = graphics(canvas);
        g.setPaint(new GradientPaint(0, 0, INK_2, width, height, INK));
        g.fillRect(0, 0, width, height);
        // Soft brand light in the corner.
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
        g.setPaint(new GradientPaint(width, 0, BRAND_LIGHT, width / 2f, height / 2f, new Color(79, 107, 255, 0)));
        g.fillOval(width / 3, -height / 4, width, height / 2 + height / 4);
        g.setComposite(AlphaComposite.SrcOver);

        brand(g, 64, 64);
        int x = 72;
        int y = 260;
        g.setColor(Color.WHITE);
        g.setFont(BOLD.deriveFont(60f));
        for (String line : wrap(g.getFontMetrics(), content.title(), width - 2 * x, 3)) {
            g.drawString(line, x, y);
            y += 72;
        }
        y += 10;
        g.setColor(new Color(159, 178, 255));
        g.setFont(BOLD.deriveFont(84f));
        g.drawString(content.price(), x, y + 40);
        y += 120;
        if (content.certification() != null) {
            pill(g, content.certification(), x, y, SUCCESS, Color.WHITE, 30, false);
            y += 96;
        } else {
            y += 24;
        }

        // Details card.
        // The card fits between the badge and the call to action: rows that do not fit are left out.
        int ctaHeight = 132;
        int ctaY = height - 96 - ctaHeight;
        int cardTop = y;
        int rowHeight = 78;
        int rows = Math.max(0, Math.min(content.details().size(), (ctaY - 48 - cardTop - 40) / rowHeight));
        int cardHeight = rows * rowHeight + 40;
        if (rows > 0) {
            g.setColor(new Color(255, 255, 255, 18));
            g.fill(new RoundRectangle2D.Float(x - 8, cardTop, width - 2 * x + 16, cardHeight, 36, 36));
            g.setColor(new Color(255, 255, 255, 40));
            g.setStroke(new BasicStroke(2f));
            g.draw(new RoundRectangle2D.Float(x - 8, cardTop, width - 2 * x + 16, cardHeight, 36, 36));
        }
        int rowY = cardTop + 20 + 52;
        for (int index = 0; index < rows; index++) {
            String[] detail = content.details().get(index);
            g.setFont(MEDIUM.deriveFont(32f));
            g.setColor(MUTED);
            g.drawString(detail[0], x + 28, rowY);
            g.setFont(BOLD.deriveFont(34f));
            g.setColor(Color.WHITE);
            FontMetrics metrics = g.getFontMetrics();
            String value = ellipsize(metrics, detail[1], (width - 2 * x) / 2);
            g.drawString(value, width - x - 28 - metrics.stringWidth(value), rowY);
            if (index < rows - 1) {
                g.setColor(new Color(255, 255, 255, 22));
                g.fillRect(x + 28, rowY + 26, width - 2 * x - 56, 2);
            }
            rowY += rowHeight;
        }

        // Call to action.
        g.setPaint(new GradientPaint(x, ctaY, BRAND_LIGHT, width - x, ctaY + ctaHeight, BRAND));
        g.fill(new RoundRectangle2D.Float(x - 8, ctaY, width - 2 * x + 16, ctaHeight, 40, 40));
        g.setColor(Color.WHITE);
        g.setFont(BOLD.deriveFont(44f));
        g.drawString("Míralo en Motoria", x + 32, ctaY + 62);
        g.setFont(MEDIUM.deriveFont(30f));
        g.setColor(new Color(226, 232, 255));
        g.drawString(ellipsize(g.getFontMetrics(), content.linkText(), width - 2 * x - 64), x + 32, ctaY + 106);
        g.dispose();
        return canvas;
    }

    // ---------- Drawing helpers ----------

    private static Graphics2D graphics(BufferedImage canvas) {
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g;
    }

    /** Scales the photo to fill the box and crops the overflow, centred. */
    private static void drawCover(Graphics2D g, BufferedImage photo, int x, int y, int width, int height) {
        double scale = Math.max((double) width / photo.getWidth(), (double) height / photo.getHeight());
        int drawWidth = (int) Math.ceil(photo.getWidth() * scale);
        int drawHeight = (int) Math.ceil(photo.getHeight() * scale);
        int left = x + (width - drawWidth) / 2;
        int top = y + (height - drawHeight) / 2;
        g.drawImage(photo, left, top, drawWidth, drawHeight, null);
    }

    /** The Motoria mark (an "M" drawn as a road on the brand blue) and the name. */
    private static void brand(Graphics2D g, int x, int y) {
        int size = 64;
        g.setPaint(new GradientPaint(x, y, BRAND_LIGHT, x + size, y + size, new Color(26, 47, 176)));
        g.fill(new RoundRectangle2D.Float(x, y, size, size, 18, 18));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(6.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        float unit = size / 40f;
        Path2D.Float road = new Path2D.Float();
        road.moveTo(x + 9 * unit, y + 29 * unit);
        road.lineTo(x + 9 * unit, y + 12 * unit);
        road.lineTo(x + 20 * unit, y + 24 * unit);
        road.lineTo(x + 31 * unit, y + 12 * unit);
        road.lineTo(x + 31 * unit, y + 29 * unit);
        g.draw(road);
        g.setColor(ACCENT);
        g.fillOval((int) (x + 28 * unit), (int) (y + 26 * unit), (int) (6 * unit), (int) (6 * unit));
        g.setColor(Color.WHITE);
        g.setFont(BOLD.deriveFont(42f));
        g.drawString("Motoria", x + size + 18, y + 46);
    }

    /**
     * Rounded label. With {@code alignRight} the label ends at {@code x}.
     */
    private static void pill(Graphics2D g, String text, int x, int y, Color background, Color foreground, float size,
                             boolean alignRight) {
        g.setFont(BOLD.deriveFont(size));
        FontMetrics metrics = g.getFontMetrics();
        int paddingX = 26;
        int height = (int) (size * 1.9f);
        int width = metrics.stringWidth(text) + 2 * paddingX;
        int left = alignRight ? x - width : x;
        g.setColor(background);
        g.fill(new RoundRectangle2D.Float(left, y, width, height, height, height));
        g.setColor(foreground);
        g.drawString(text, left + paddingX, y + (height + metrics.getAscent() - metrics.getDescent()) / 2);
    }

    /**
     * Draws the chips in rows above {@code bottom} (bottom up) and returns the top of the block.
     */
    private static int chips(Graphics2D g, List<String> facts, int x, int bottom, int maxWidth) {
        g.setFont(MEDIUM.deriveFont(34f));
        FontMetrics metrics = g.getFontMetrics();
        int height = 64;
        int gap = 14;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        int rowWidth = 0;
        for (String fact : facts) {
            int width = metrics.stringWidth(fact) + 48;
            if (!row.isEmpty() && rowWidth + gap + width > maxWidth) {
                rows.add(row);
                row = new ArrayList<>();
                rowWidth = 0;
            }
            row.add(fact);
            rowWidth += (row.size() > 1 ? gap : 0) + width;
        }
        if (!row.isEmpty()) {
            rows.add(row);
        }
        int top = bottom - rows.size() * (height + gap) + gap;
        int y = top;
        for (List<String> line : rows) {
            int left = x;
            for (String fact : line) {
                int width = metrics.stringWidth(fact) + 48;
                g.setColor(new Color(255, 255, 255, 38));
                g.fill(new RoundRectangle2D.Float(left, y, width, height, height, height));
                g.setColor(Color.WHITE);
                g.drawString(fact, left + 24, y + (height + metrics.getAscent() - metrics.getDescent()) / 2);
                left += width + gap;
            }
            y += height + gap;
        }
        return top;
    }

    static List<String> wrap(FontMetrics metrics, String text, int maxWidth, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.strip().split("\\s+")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (metrics.stringWidth(candidate) <= maxWidth || current.isEmpty()) {
                current.setLength(0);
                current.append(candidate);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        if (lines.size() > maxLines) {
            List<String> kept = new ArrayList<>(lines.subList(0, maxLines));
            kept.set(maxLines - 1, ellipsize(metrics, kept.get(maxLines - 1) + " …", maxWidth));
            return kept;
        }
        for (int index = 0; index < lines.size(); index++) {
            lines.set(index, ellipsize(metrics, lines.get(index), maxWidth));
        }
        return lines;
    }

    static String ellipsize(FontMetrics metrics, String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (metrics.stringWidth(text) <= maxWidth) {
            return text;
        }
        String value = text;
        while (!value.isEmpty() && metrics.stringWidth(value + "…") > maxWidth) {
            value = value.substring(0, value.length() - 1);
        }
        return value.strip() + "…";
    }

    private static BufferedImage decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null || (long) image.getWidth() * image.getHeight() > MAX_PHOTO_PIXELS) {
                return null;
            }
            return image;
        } catch (IOException exception) {
            return null;
        }
    }

    static byte[] jpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(output)) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.88f);
            writer.write(null, new IIOImage(image, null, null), param);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            writer.dispose();
        }
        return output.toByteArray();
    }

    private static Font load(String resource) {
        try (InputStream input = SocialImageRenderer.class.getResourceAsStream(resource)) {
            if (input == null) {
                throw new IllegalStateException("Missing font " + resource);
            }
            return Font.createFont(Font.TRUETYPE_FONT, input);
        } catch (IOException | FontFormatException exception) {
            throw new IllegalStateException("Cannot load font " + resource, exception);
        }
    }
}
