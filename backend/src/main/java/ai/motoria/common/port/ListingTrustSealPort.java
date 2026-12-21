package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Implemented by {@code listing} (add-sello-trust-verified): the «Motoria Trust Verified» seal of a listing as other
 * modules show it (the public certificate check, the verification report).
 */
public interface ListingTrustSealPort {

    Optional<TrustSealSnapshot> find(UUID listingId);

    /**
     * @param status            ACTIVE, INCOMPLETE, EXPIRED or SUSPENDED; the badge only when ACTIVE
     * @param suspensionReasons reasons while SUSPENDED (VIN_MISMATCH, MECHANICAL_RISK, REGISTRY_IMPEDIMENT, NEW_DAMAGE,
     *                          CRITICAL_ALERT), empty otherwise
     */
    record TrustSealSnapshot(String status, Instant validUntil, Instant registryValidUntil,
                             Instant aiInspectionValidUntil, Instant mechanicalReviewValidUntil,
                             List<String> observations, List<String> suspensionReasons, Instant suspendedSince) {

        public boolean active() {
            return "ACTIVE".equals(status);
        }
    }
}
