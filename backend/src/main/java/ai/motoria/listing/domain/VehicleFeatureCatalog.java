package ai.motoria.listing.domain;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.listing.exception.ListingErrorCodes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Validation and stable order of the declared equipment (add-caracteristicas-vehiculo, design D1 and D4).
 */
public final class VehicleFeatureCatalog {

    /** Maximum length of the free text for what is not in the catalog. */
    public static final int EXTRA_MAX_LENGTH = 500;

    private VehicleFeatureCatalog() {
    }

    /**
     * Resolves the codes sent by the seller. Unknown codes give {@code LISTING_FEATURE_UNKNOWN} and repeated codes
     * {@code LISTING_FEATURE_DUPLICATED} (HTTP 400, with the offending codes as details). The result follows the
     * catalog order, whatever the order of the request.
     */
    public static List<VehicleFeature> resolve(List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        Set<String> unknown = new LinkedHashSet<>();
        Set<String> duplicated = new LinkedHashSet<>();
        Set<VehicleFeature> resolved = EnumSet.noneOf(VehicleFeature.class);
        for (String code : codes) {
            VehicleFeature feature = find(code);
            if (feature == null) {
                unknown.add(String.valueOf(code));
            } else if (!resolved.add(feature)) {
                duplicated.add(feature.name());
            }
        }
        if (!unknown.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_FEATURE_UNKNOWN,
                    "Unknown vehicle feature code", new ArrayList<>(unknown));
        }
        if (!duplicated.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_FEATURE_DUPLICATED,
                    "Repeated vehicle feature code", new ArrayList<>(duplicated));
        }
        return sorted(resolved);
    }

    /**
     * Reads stored codes: unknown values (a code removed from the catalog) and repetitions are ignored.
     */
    public static List<VehicleFeature> fromStored(List<String> stored) {
        if (stored == null || stored.isEmpty()) {
            return List.of();
        }
        Set<VehicleFeature> features = EnumSet.noneOf(VehicleFeature.class);
        for (String code : stored) {
            VehicleFeature feature = find(code);
            if (feature != null) {
                features.add(feature);
            }
        }
        return sorted(features);
    }

    /**
     * Rejects an extra text longer than {@link #EXTRA_MAX_LENGTH} after sanitizing ({@code LISTING_FEATURES_EXTRA_TOO_LONG}).
     */
    public static String checkExtra(String extra) {
        if (extra == null || extra.isBlank()) {
            return null;
        }
        String trimmed = extra.trim();
        if (trimmed.length() > EXTRA_MAX_LENGTH) {
            throw new InvalidRequestException(ListingErrorCodes.LISTING_FEATURES_EXTRA_TOO_LONG,
                    "The extra equipment text is too long");
        }
        return trimmed;
    }

    private static VehicleFeature find(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim();
        for (VehicleFeature feature : VehicleFeature.values()) {
            if (feature.name().equals(normalized)) {
                return feature;
            }
        }
        return null;
    }

    private static List<VehicleFeature> sorted(Set<VehicleFeature> features) {
        return features.stream().sorted(Comparator.comparingInt(VehicleFeature::ordinal)).toList();
    }
}
