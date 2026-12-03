package ai.motoria.common.port;

import java.util.UUID;

/**
 * Contact data of a profile. Any value may be null when the user did not fill it in.
 */
public record UserContactSnapshot(
        UUID userId,
        String fullName,
        String phone,
        String email) {
}
