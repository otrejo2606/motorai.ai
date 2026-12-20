package ai.motoria.coverage.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

/**
 * Target times of each claim status (design D4): acknowledgement of the report, 4 h of human review, 48 h of diagnosis
 * and 24 h for the provider's decision after the quote. A status without a target never becomes overdue. The values
 * are configuration (they come from the agreement with the provider and each workshop).
 */
public final class ClaimSla {

    private final Map<ClaimStatus, Duration> targets;

    public ClaimSla(Map<ClaimStatus, Duration> targets) {
        this.targets = new EnumMap<>(ClaimStatus.class);
        targets.forEach((status, duration) -> {
            if (duration != null && !duration.isNegative() && !duration.isZero()) {
                this.targets.put(status, duration);
            }
        });
    }

    public static ClaimSla defaults() {
        return new ClaimSla(Map.of(ClaimStatus.REPORTED, Duration.ofHours(1), ClaimStatus.IN_REVIEW, Duration.ofHours(4),
                ClaimStatus.DIAGNOSIS, Duration.ofHours(48), ClaimStatus.QUOTED, Duration.ofHours(24)));
    }

    /** When the status must be left, or null when it has no target. */
    public Instant dueAt(ClaimStatus status, Instant since) {
        Duration target = targets.get(status);
        return target == null ? null : since.plus(target);
    }

    public Duration target(ClaimStatus status) {
        return targets.get(status);
    }
}
