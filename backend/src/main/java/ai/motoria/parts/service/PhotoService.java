package ai.motoria.parts.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.MediaPort;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.exception.PartsErrorCodes;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Product photos of the stores (add-marketplace-accesorios): only PNG or JPEG, decoded and re-encoded as JPEG (at
 * most 1600 px per side), which drops any metadata (GPS, camera) and anything that is not an image, then stored in the
 * public bucket under a key made of ids and a hash, never of the file name.
 */
@ApplicationScoped
public class PhotoService {

    static final int MAX_SIDE = 1600;

    @Inject
    MediaPort mediaPort;

    @Inject
    PartsSettings settings;

    public String publish(UUID storeId, PartsRequests.Logo request) {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(request.contentBase64().strip());
        } catch (IllegalArgumentException exception) {
            throw invalid();
        }
        if (bytes.length > settings.photoMaxBytes()) {
            throw new InvalidRequestException(PartsErrorCodes.PARTS_PHOTO_INVALID, "Photo too large",
                    List.of("PARTS_LOGO_TOO_LARGE"));
        }
        byte[] jpeg = reencode(bytes);
        String key = "parts/products/" + storeId + "/" + sha16(jpeg) + ".jpg";
        return mediaPort.publishPublicImage(key, jpeg);
    }

    static byte[] reencode(byte[] bytes) {
        if (!LogoSanitizer.isPng(bytes) && !LogoSanitizer.isJpeg(bytes)) {
            throw invalid();
        }
        BufferedImage source;
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalid();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                // Checked before decoding, so a small file cannot expand into a huge bitmap.
                if (width < 200 || height < 200 || width > 8000 || height > 8000) {
                    throw invalid();
                }
                source = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof InvalidRequestException invalid) {
                throw invalid;
            }
            throw invalid();
        }
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.setColor(java.awt.Color.WHITE);
        graphics.fillRect(0, 0, width, height);
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(out)) {
            ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.85f);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(target, null, null), param);
            writer.dispose();
            stream.flush();
            return out.toByteArray();
        } catch (IOException exception) {
            throw invalid();
        }
    }

    private static String sha16(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)).substring(0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static InvalidRequestException invalid() {
        return new InvalidRequestException(PartsErrorCodes.PARTS_PHOTO_INVALID, "Only PNG or JPEG photos of at least "
                + "200 px", List.of("PARTS_PHOTO_INVALID"));
    }
}
