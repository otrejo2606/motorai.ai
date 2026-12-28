package ai.motoria.ai.integration;

import ai.motoria.common.file.SafeImages;
import jakarta.enterprise.context.ApplicationScoped;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.Iterator;

/**
 * Reduces a vehicle photo to a bounded size and encodes it as JPEG in base64 for the vision model (F2 design D4).
 * The photo was validated by media when it was confirmed; its size is checked again on the header before decoding.
 */
@ApplicationScoped
public class VisionImageEncoder {

    private static final float JPEG_QUALITY = 0.85f;
    /** Same limits as the upload of a photo (media ImageSanitizer). */
    static final int MAX_SOURCE_SIDE = 12000;
    static final long MAX_SOURCE_PIXELS = 60_000_000L;

    public String toJpegBase64(byte[] content, int maxSide) {
        int targetSide = Math.max(256, maxSide);
        BufferedImage source;
        try {
            // The header is checked before decoding (the stored original is not trusted to be the confirmed one), and
            // the photo is decoded subsampled close to the size sent to the model (audit M1/M2).
            source = SafeImages.decode(content, MAX_SOURCE_SIDE, MAX_SOURCE_PIXELS, SafeImages.MAX_DECODED_PIXELS,
                    targetSide).image();
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to decode the photo", exception);
        }
        BufferedImage scaled = scale(source, targetSide);
        return Base64.getEncoder().encodeToString(encode(scaled));
    }

    static BufferedImage scale(BufferedImage source, int maxSide) {
        int width = source.getWidth();
        int height = source.getHeight();
        double ratio = Math.min(1.0, (double) maxSide / Math.max(width, height));
        int targetWidth = Math.max(1, (int) Math.round(width * ratio));
        int targetHeight = Math.max(1, (int) Math.round(height * ratio));
        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private static byte[] encode(BufferedImage image) {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            throw new IllegalStateException("No JPEG writer available");
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ImageOutputStream imageOutput = ImageIO.createImageOutputStream(output)) {
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            parameters.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(imageOutput);
            writer.write(null, new IIOImage(image, null, null), parameters);
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to encode the photo", exception);
        } finally {
            writer.dispose();
        }
        return output.toByteArray();
    }
}
