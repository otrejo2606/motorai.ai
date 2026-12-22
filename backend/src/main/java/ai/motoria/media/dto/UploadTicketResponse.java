package ai.motoria.media.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * The client PUTs the file to {@code uploadUrl} with the same Content-Type and size, and the {@code uploadHeaders}
 * (signed with the URL, e.g. the server-side encryption), then calls confirm.
 */
public record UploadTicketResponse(
        UUID mediaId,
        String uploadUrl,
        Instant expiresAt,
        Map<String, String> uploadHeaders) {

    public UploadTicketResponse(UUID mediaId, String uploadUrl, Instant expiresAt) {
        this(mediaId, uploadUrl, expiresAt, Map.of());
    }
}
