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
     * What the latest completed inspections say about a suspension of the seal (design D7), whatever level they got:
     * an inspection with a VIN mismatch is never certified, but it must still suspend the seal.
     */
    default SuspensionSignals suspensionSignals(UUID listingId) {
        return SuspensionSignals.NONE;
    }

    /**
     * @param vinMismatch        the latest inspection of either mode has an open or confirmed VIN mismatch alert
     * @param mechanicalCritical critical codes (ALERT_*, DAMAGE_*) of the latest partner inspection, the workshop
     * @param otherCritical      critical codes of the latest remote inspection
     * @param newDamages         PANEL.TYPE of the damages that the latest inspection of a mode reports and the previous
     *                           inspection of the same mode did not
     * @param latestInspectionAt decision date of the latest completed inspection, null if none
     */
    record SuspensionSignals(boolean vinMismatch, List<String> mechanicalCritical, List<String> otherCritical,
                             List<String> newDamages, Instant latestInspectionAt) {

        public static final SuspensionSignals NONE = new SuspensionSignals(false, List.of(), List.of(), List.of(), null);

        public SuspensionSignals {
            mechanicalCritical = mechanicalCritical == null ? List.of() : List.copyOf(mechanicalCritical);
            otherCritical = otherCritical == null ? List.of() : List.copyOf(otherCritical);
            newDamages = newDamages == null ? List.of() : List.copyOf(newDamages);
        }
    }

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
