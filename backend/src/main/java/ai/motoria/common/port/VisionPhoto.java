package ai.motoria.common.port;

import java.util.UUID;

public record VisionPhoto(
        String slot,
        UUID mediaId) {
}
