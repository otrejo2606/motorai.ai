package ai.motoria.media.integration;

import java.time.Instant;
import java.util.Map;

/**
 * A presigned URL and the headers the client must send with it (they are part of the signature), such as
 * {@code x-amz-server-side-encryption} when uploads are encrypted at rest.
 */
public record PresignedUrl(
        String url,
        Instant expiresAt,
        Map<String, String> headers) {

    public PresignedUrl(String url, Instant expiresAt) {
        this(url, expiresAt, Map.of());
    }
}
