package ai.motoria.catalog.service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;

/**
 * What a make logo may be (add-logos-marcas, design D3): an SVG (sanitized by {@link SvgLogoSanitizer}), a PNG or a
 * WEBP of at most {@link #MAX_BYTES} and at most {@link #MAX_SIDE} pixels a side. The type is read from the content,
 * never from the name of the file. A PNG is written again without its metadata chunks (same pixels); a WEBP is kept as
 * it came after checking its header.
 */
public final class MakeLogoFiles {

    public static final int MAX_BYTES = 200 * 1024;
    public static final int MAX_SIDE = 2048;

    public static final String SVG = "image/svg+xml";
    public static final String PNG = "image/png";
    public static final String WEBP = "image/webp";

    private static final byte[] PNG_MAGIC = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};

    private MakeLogoFiles() {
    }

    /** A logo ready to publish: the bytes to store, their type and the extension of the key. */
    public record Checked(byte[] content, String contentType, String extension) {
    }

    public static Checked check(byte[] content) throws SvgLogoSanitizer.Rejected {
        if (content == null || content.length == 0) {
            throw new SvgLogoSanitizer.Rejected("The file is empty");
        }
        if (content.length > MAX_BYTES) {
            throw new SvgLogoSanitizer.Rejected("The logo is larger than 200 KB");
        }
        if (startsWith(content, PNG_MAGIC)) {
            return new Checked(rewritePng(content), PNG, "png");
        }
        if (isWebp(content)) {
            checkWebpSize(content);
            return new Checked(content, WEBP, "webp");
        }
        if (looksLikeSvg(content)) {
            byte[] clean = SvgLogoSanitizer.sanitize(content);
            if (clean.length > MAX_BYTES) {
                throw new SvgLogoSanitizer.Rejected("The logo is larger than 200 KB");
            }
            return new Checked(clean, SVG, "svg");
        }
        throw new SvgLogoSanitizer.Rejected("The logo must be an SVG, PNG or WEBP image");
    }

    static boolean looksLikeSvg(byte[] content) {
        String head = new String(content, 0, Math.min(content.length, 4096), StandardCharsets.UTF_8)
                .replace("\uFEFF", "").stripLeading();
        return head.startsWith("<?xml") || head.startsWith("<svg") || head.startsWith("<!--");
    }

    private static boolean isWebp(byte[] content) {
        return content.length > 30 && content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P'
                && content[12] == 'V' && content[13] == 'P' && content[14] == '8';
    }

    /** Width and height from the VP8, VP8L or VP8X header. */
    private static void checkWebpSize(byte[] content) throws SvgLogoSanitizer.Rejected {
        int width;
        int height;
        byte chunk = content[15];
        if (chunk == 'X') {
            width = 1 + u24(content, 24);
            height = 1 + u24(content, 27);
        } else if (chunk == 'L') {
            int bits = (content[21] & 0xff) | (content[22] & 0xff) << 8 | (content[23] & 0xff) << 16
                    | (content[24] & 0xff) << 24;
            width = 1 + (bits & 0x3fff);
            height = 1 + ((bits >> 14) & 0x3fff);
        } else if (chunk == ' ') {
            width = ((content[26] & 0xff) | (content[27] & 0xff) << 8) & 0x3fff;
            height = ((content[28] & 0xff) | (content[29] & 0xff) << 8) & 0x3fff;
        } else {
            throw new SvgLogoSanitizer.Rejected("The WEBP file is not valid");
        }
        checkSide(width, height);
    }

    private static int u24(byte[] content, int offset) {
        return (content[offset] & 0xff) | (content[offset + 1] & 0xff) << 8 | (content[offset + 2] & 0xff) << 16;
    }

    private static byte[] rewritePng(byte[] content) throws SvgLogoSanitizer.Rejected {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new SvgLogoSanitizer.Rejected("The PNG file is not valid");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                // The size is checked before decoding: a small file cannot expand into a huge image.
                checkSide(reader.getWidth(0), reader.getHeight(0));
                BufferedImage image = reader.read(0);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "png", out)) {
                    throw new SvgLogoSanitizer.Rejected("The PNG file could not be written");
                }
                byte[] rewritten = out.toByteArray();
                if (rewritten.length > MAX_BYTES) {
                    throw new SvgLogoSanitizer.Rejected("The logo is larger than 200 KB");
                }
                return rewritten;
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            throw new SvgLogoSanitizer.Rejected("The PNG file is not valid");
        }
    }

    private static void checkSide(int width, int height) throws SvgLogoSanitizer.Rejected {
        if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
            throw new SvgLogoSanitizer.Rejected("The logo must be at most 2048 pixels a side");
        }
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        if (content.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if (content[index] != prefix[index]) {
                return false;
            }
        }
        return true;
    }
}
