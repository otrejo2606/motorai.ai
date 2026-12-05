package ai.motoria.common.port;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code media}. Callers authorize the business action; every content read and
 * every read URL issued through this port is written to the media access log with its purpose.
 */
public interface MediaPort {

    Optional<MediaSnapshot> findMedia(UUID mediaId);

    List<PhotoSlotSnapshot> photoProtocol(String countryCode);

    byte[] readContent(UUID mediaId, String purpose);

    /**
     * Renders the pages of a confirmed PDF as private PNG media objects (idempotent) and returns their ids in page order.
     */
    List<UUID> ensurePdfPageImages(UUID pdfMediaId);

    MediaReadUrl createReadUrl(UUID mediaId, String purpose);

    /**
     * Checks with the local classifier that a confirmed listing photo shows the expected protocol slot
     * (add-captura-guiada-fotos). Never throws for a classifier failure: the result is UNAVAILABLE. Must be called
     * outside a database transaction: the image is read in its own short transaction and the classifier call runs
     * without one.
     */
    PhotoAngleCheckResult checkPhotoAngle(UUID mediaId, String expectedSlot);

    /**
     * 64-bit dHash of a confirmed photo (F2 design D5). Computed and stored on first use for photos confirmed before
     * F2. Empty when the media is not a decodable confirmed photo.
     */
    Optional<Long> perceptualHash(UUID mediaId);

    /**
     * Other confirmed photos whose perceptual hash is at most {@code maxDistance} bits away, closest first.
     */
    List<SimilarPhoto> findSimilarPhotos(UUID mediaId, int maxDistance, int limit);
}
