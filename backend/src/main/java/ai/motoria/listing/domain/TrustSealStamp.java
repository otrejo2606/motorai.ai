package ai.motoria.listing.domain;

import java.time.Instant;
import java.util.List;

/**
 * Evidence of the three reviews as stored on the listing (add-sello-trust-verified, design D3): when each review was
 * done and until when it counts (validity taken from the configuration when the evidence was refreshed), the critical
 * alerts and the minor observations. Whether the seal is shown is decided at read time with {@link TrustSealPolicy}.
 *
 * @param criticalReasons codes of the critical alerts (empty when none)
 * @param observations    codes of the minor observations, always shown next to the seal
 */
public record TrustSealStamp(
        Instant registryAt,
        Instant registryUntil,
        Instant aiInspectionAt,
        Instant aiInspectionUntil,
        Instant mechanicalReviewAt,
        Instant mechanicalReviewUntil,
        List<String> criticalReasons,
        List<String> observations) {

    public static final TrustSealStamp EMPTY = new TrustSealStamp(null, null, null, null, null, null, List.of(), List.of());

    public TrustSealStamp {
        criticalReasons = criticalReasons == null ? List.of() : List.copyOf(criticalReasons);
        observations = observations == null ? List.of() : List.copyOf(observations);
    }
}
