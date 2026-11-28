package ai.motoria.notary.dto;

import ai.motoria.notary.domain.NotaryStatus;

import java.time.Instant;

public record NotaryStatusChangeResponse(
        NotaryStatus fromStatus,
        NotaryStatus toStatus,
        String reason,
        String changedBy,
        Instant changedAt) {
}
