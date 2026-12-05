package ai.motoria.common.port;

import java.util.UUID;

/**
 * A confirmed photo whose perceptual hash is close to another one.
 *
 * @param kind     LISTING_PHOTO or INSPECTION_PHOTO
 * @param distance Hamming distance between the two 64-bit hashes
 */
public record SimilarPhoto(
        UUID mediaId,
        UUID ownerId,
        String kind,
        int distance) {
}
