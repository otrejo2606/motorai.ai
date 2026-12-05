package ai.motoria.common.port;

import java.util.UUID;

/**
 * @param kind        REGISTRY_DOCUMENT, LISTING_PHOTO, IDENTITY_DOCUMENT, REGISTRY_PAGE_IMAGE, NOTARY_DOCUMENT or
 *                    INSPECTION_PHOTO
 * @param status      PENDING_UPLOAD, CONFIRMED or REJECTED
 * @param exifPresent whether the original photo carried EXIF capture metadata (F2); null when not an image
 */
public record MediaSnapshot(
        UUID id,
        UUID ownerId,
        String kind,
        String photoSlot,
        String status,
        String contentType,
        String publicUrl,
        String sha256,
        Boolean exifPresent) {

    public static final String STATUS_CONFIRMED = "CONFIRMED";

    public boolean isConfirmed() {
        return STATUS_CONFIRMED.equals(status);
    }
}
