package ai.motoria.common.port;

import java.util.UUID;

public record ListingPhotoRef(
        String slot,
        UUID mediaId) {
}
