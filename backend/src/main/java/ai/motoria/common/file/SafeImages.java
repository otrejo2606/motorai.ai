package ai.motoria.common.file;

import ai.motoria.common.exception.MotoriaException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.Iterator;
import java.util.concurrent.Semaphore;

/**
 * Untrusted images (photos uploaded by users) decoded with bounded memory. The size is read from the header with an
 * {@link ImageReader} before anything is decoded; an image over the caller's limits is refused with {@link TooLarge};
 * a larger image than the caller needs is decoded with source subsampling (the JDK readers then only keep the
 * subsampled bitmap), so the decoded bitmap never passes {@code maxDecodedPixels}. At most
 * {@code motoria.files.image.max-concurrent-decodes} images are decoded at once in the process; a request waits
 * {@code motoria.files.image.decode-wait} for its turn and is then refused with {@code FILE_PROCESSING_BUSY}.
 */
public final class SafeImages {

    /** Default limit of a decoded bitmap (about 24 MP, 96 MB as RGB). */
    public static final long MAX_DECODED_PIXELS = FileLimits.longValue("motoria.files.image.max-decoded-pixels", 24_000_000L);

    private static final Duration DECODE_WAIT = FileLimits.durationValue("motoria.files.image.decode-wait", Duration.ofSeconds(20));
    private static final Semaphore DECODES = new Semaphore(
            (int) Math.max(1, FileLimits.longValue("motoria.files.image.max-concurrent-decodes", 3)), true);

    /** The image's size (from its header) is over the caller's limits. */
    public static final class TooLarge extends IOException {

        public TooLarge(String message) {
            super(message);
        }
    }

    /** Size of an image read from its header, and its format name. */
    public record Dimensions(int width, int height, String format) {

        public long pixels() {
            return (long) width * height;
        }
    }

    /** The decoded bitmap and the size of the source image. */
    public record Decoded(BufferedImage image, int sourceWidth, int sourceHeight) {
    }

    private SafeImages() {
    }

    /** Size from the header, without decoding the pixels; {@link IOException} when no reader understands the image. */
    public static Dimensions dimensions(byte[] content) throws IOException {
        if (content == null || content.length == 0) {
            throw new IOException("Empty image");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            ImageReader reader = reader(input);
            try {
                reader.setInput(input, true, true);
                return new Dimensions(reader.getWidth(0), reader.getHeight(0), reader.getFormatName());
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException exception) {
            throw new IOException("Unreadable image", exception);
        }
    }

    /** Refuses with {@link TooLarge} an image whose header gives a side or area over the limits. */
    public static Dimensions checkDimensions(byte[] content, int maxSide, long maxPixels) throws IOException {
        Dimensions dimensions = dimensions(content);
        check(dimensions.width(), dimensions.height(), maxSide, maxPixels);
        return dimensions;
    }

    /**
     * Decodes the first image. The source must be at most {@code maxSide} per side and {@code maxSourcePixels} in area
     * (checked on the header); the decoded bitmap is subsampled to at most {@code maxDecodedPixels} and, when
     * {@code targetLongSide > 0}, to the smallest integer factor that keeps its long side at or above that target.
     */
    public static Decoded decode(byte[] content, int maxSide, long maxSourcePixels, long maxDecodedPixels,
                                 int targetLongSide) throws IOException {
        if (content == null || content.length == 0) {
            throw new IOException("Empty image");
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            ImageReader reader = reader(input);
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                check(width, height, maxSide, maxSourcePixels);
                int factor = subsampling(width, height, Math.min(maxDecodedPixels, MAX_DECODED_PIXELS), targetLongSide);
                ImageReadParam parameters = reader.getDefaultReadParam();
                if (factor > 1) {
                    parameters.setSourceSubsampling(factor, factor, 0, 0);
                }
                BufferedImage image;
                try (FileLimits.Permit ignored = FileLimits.acquire(DECODES, DECODE_WAIT)) {
                    image = reader.read(0, parameters);
                }
                if (image == null) {
                    throw new IOException("Unreadable image");
                }
                return new Decoded(image, width, height);
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException exception) {
            if (exception instanceof MotoriaException motoria) {
                throw motoria;
            }
            throw new IOException("Unreadable image", exception);
        }
    }

    /**
     * Smallest factor that keeps the decoded area under {@code maxDecodedPixels}; raised (without going under the
     * target) when the caller only needs a long side of {@code targetLongSide}.
     */
    static int subsampling(int width, int height, long maxDecodedPixels, int targetLongSide) {
        int factor = 1;
        while (decodedPixels(width, height, factor) > maxDecodedPixels) {
            factor++;
        }
        if (targetLongSide > 0) {
            int longSide = Math.max(width, height);
            factor = Math.max(factor, longSide / targetLongSide);
        }
        return Math.max(1, factor);
    }

    private static long decodedPixels(int width, int height, int factor) {
        return (long) ((width + factor - 1) / factor) * ((height + factor - 1) / factor);
    }

    private static void check(int width, int height, int maxSide, long maxPixels) throws IOException {
        if (width < 1 || height < 1) {
            throw new IOException("The image has no pixels");
        }
        if (width > maxSide || height > maxSide || (long) width * height > maxPixels) {
            throw new TooLarge("The image dimensions are too large");
        }
    }

    private static ImageReader reader(ImageInputStream input) throws IOException {
        if (input == null) {
            throw new IOException("Unreadable image");
        }
        Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
        if (!readers.hasNext()) {
            throw new IOException("Unsupported image format");
        }
        return readers.next();
    }
}
