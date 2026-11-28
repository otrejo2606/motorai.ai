package ai.motoria.notary.event;

import ai.motoria.notary.domain.NotaryStatus;

import java.util.UUID;

/**
 * No personal data: the consumers read what they need with the ids.
 */
public record NotaryStatusPayload(UUID applicationId, UUID userId, NotaryStatus status) {
}
