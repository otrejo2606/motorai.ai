package ai.motoria.listing.domain;

import java.time.Instant;
import java.util.List;

/**
 * What the registry and the inspections say about a listing right now (add-sello-trust-verified, design D3).
 *
 * @param registryAt         last verified registry check of the vehicle, null when the registry data is not verified
 * @param aiInspectionAt     last completed inspection with a certified level behind a valid certificate
 * @param mechanicalReviewAt last completed partner inspection (mechanical review at the workshop)
 */
public record TrustSealEvidence(
        Instant registryAt,
        Instant aiInspectionAt,
        Instant mechanicalReviewAt,
        List<String> criticalReasons,
        List<String> observations) {
}
