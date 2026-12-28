package ai.motoria.parts.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.file.SafeImages;
import ai.motoria.common.port.MediaPort;
import ai.motoria.parts.dto.PartsRequests;
import ai.motoria.parts.exception.PartsErrorCodes;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Product photos of the stores (add-marketplace-accesorios): only PNG or JPEG, decoded and re-encoded as JPEG (at
 * most 1600 px per side), which drops any metadata (GPS, camera) and anything that is not an image, then stored in the
 * public bucket under a key made of ids and a hash, never of the file name.
 */
@ApplicationScoped
public class PhotoService {

    static final int MAX_SIDE = 1600;
    static final String KEY_PREFIX = "parts/products/";
    /** File name of a published photo: 16 hex characters of its hash. */
    private static final Pattern PHOTO_FILE = Pattern.compile("[0-9a-f]{16}\\.jpg");
    static final int MIN_SIDE = 200;
    static final int MAX_SOURCE_SIDE = 8000;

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
        String key = KEY_PREFIX + storeId + "/" + sha16(jpeg) + ".jpg";
        return mediaPort.publishPublicImage(key, jpeg);
    }

    /**
     * The photos an offer of the store may show (audit B4): only the store's own uploads, as the public URL that
     * {@link #publish} returned or as its key ({@code parts/products/<store>/<hash>.jpg}); any other address (an
     * external site, another store's folder, another bucket) is refused. Keys are returned as their public URL.
     */
    public List<String> ownedPhotos(UUID storeId, List<String> photos) {
        if (photos == null) {
            return null;
        }
        String keyPrefix = KEY_PREFIX + storeId + "/";
        String urlPrefix = null;
        List<String> owned = new ArrayList<>(photos.size());
        for (String photo : photos) {
            if (photo == null || photo.isBlank()) {
                continue;
            }
            String value = photo.strip();
            if (value.startsWith(keyPrefix) && PHOTO_FILE.matcher(value.substring(keyPrefix.length())).matches()) {
                owned.add(mediaPort.publicFileUrl(value));
                continue;
            }
            if (urlPrefix == null) {
                urlPrefix = mediaPort.publicFileUrl(keyPrefix);
            }
            if (!value.startsWith(urlPrefix) || !PHOTO_FILE.matcher(value.substring(urlPrefix.length())).matches()) {
                throw new InvalidRequestException(PartsErrorCodes.PARTS_OFFER_INVALID, "photos", List.of("photos"));
            }
            owned.add(value);
        }
        return owned;
    }

    static byte[] reencode(byte[] bytes) {
        if (!LogoSanitizer.isPng(bytes) && !LogoSanitizer.isJpeg(bytes)) {
            throw invalid();
        }
        BufferedImage source;
        try {
            // The size is checked on the header before decoding, so a small file cannot expand into a huge bitmap, and
            // the photo is decoded subsampled close to the published size (never over about 24 MP, audit M2).
            SafeImages.Dimensions dimensions = SafeImages.dimensions(bytes);
            if (dimensions.width() < MIN_SIDE || dimensions.height() < MIN_SIDE) {
                throw invalid();
            }
            source = SafeImages.decode(bytes, MAX_SOURCE_SIDE, (long) MAX_SOURCE_SIDE * MAX_SOURCE_SIDE,
                    SafeImages.MAX_DECODED_PIXELS, MAX_SIDE).image();
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof MotoriaException motoria) {
                throw motoria;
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
