package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code inspection} (add-sello-trust-verified, design D3): the inspection side of the «Motoria Trust
 * Verified» seal of a listing.
 */
public interface TrustSealEvidencePort {

    InspectionSealEvidence forListing(UUID listingId);

    /**
     * @param aiInspectedAt        decision date of the last completed inspection with a certified level (null if none)
     * @param mechanicalReviewedAt decision date of the last completed partner inspection with at least
     *                             PARTNER_INSPECTED (null if none)
     * @param criticalReasons      codes of critical alerts and damages of those inspections
     * @param observations         codes of minor alerts and damages of those inspections
     */
    record InspectionSealEvidence(Instant aiInspectedAt, Instant mechanicalReviewedAt, List<String> criticalReasons,
                                  List<String> observations) {

        public static final InspectionSealEvidence NONE = new InspectionSealEvidence(null, null, List.of(), List.of());
    }
}
