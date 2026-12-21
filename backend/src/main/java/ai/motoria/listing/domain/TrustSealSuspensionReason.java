package ai.motoria.listing.domain;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Why the «Motoria Trust Verified» seal is suspended (add-sello-trust-verified, design D7). Each critical code of the
 * seal evidence belongs to one reason; the reasons are what the buyer, the seller and the backoffice read.
 */
public enum TrustSealSuspensionReason {
    /** The VIN differs between the registry, the listing photos and the inspection at the workshop. */
    VIN_MISMATCH,
    /** The workshop marked a critical mechanical risk (critical alert or damage of the partner inspection). */
    MECHANICAL_RISK,
    /** The registry shows an impediment: pledge, seizure, annotation, collision or an owner that does not match. */
    REGISTRY_IMPEDIMENT,
    /** A damage appeared after the last review (reported by the backoffice or found by a new inspection). */
    NEW_DAMAGE,
    /** Any other critical alert of the inspections (fraud signal, severe or structural damage). */
    CRITICAL_ALERT;

    public static final String REGISTRY_PREFIX = "REGISTRY_";
    public static final String MECHANICAL_PREFIX = "MECHANICAL_";
    public static final String NEW_DAMAGE_PREFIX = "NEW_DAMAGE_";
    /** VIN read in the listing photo differs from the registry VIN. */
    public static final String LISTING_VIN_MISMATCH = "LISTING_VIN_MISMATCH";
    public static final String INSPECTION_VIN_MISMATCH = "ALERT_VIN_MISMATCH";
    /** A damage reported by the backoffice after the last review, pending a new inspection. */
    public static final String NEW_DAMAGE_REPORTED = NEW_DAMAGE_PREFIX + "REPORTED";

    /** Reason of one critical code. */
    public static TrustSealSuspensionReason of(String code) {
        if (code.startsWith(REGISTRY_PREFIX)) {
            return REGISTRY_IMPEDIMENT;
        }
        if (code.equals(LISTING_VIN_MISMATCH) || code.equals(INSPECTION_VIN_MISMATCH)
                || code.equals(MECHANICAL_PREFIX + INSPECTION_VIN_MISMATCH)) {
            return VIN_MISMATCH;
        }
        if (code.startsWith(MECHANICAL_PREFIX)) {
            return MECHANICAL_RISK;
        }
        if (code.startsWith(NEW_DAMAGE_PREFIX)) {
            return NEW_DAMAGE;
        }
        return CRITICAL_ALERT;
    }

    /** Distinct reasons of the codes, in the order of the enum. */
    public static List<TrustSealSuspensionReason> of(Collection<String> codes) {
        Set<TrustSealSuspensionReason> reasons = EnumSet.noneOf(TrustSealSuspensionReason.class);
        if (codes != null) {
            codes.forEach(code -> reasons.add(of(code)));
        }
        return List.copyOf(reasons);
    }
}
