package ai.motoria.listing.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Publication rules (design D7, task 6.3, changed by add-publicacion-pagada): title and description written, brand,
 * model and year known (declared by the seller or from the registry), seller identity LEVEL_2 or more and every
 * required protocol photo. A photo that must be repeated (angle MISMATCH or rejected by the analyst) also blocks.
 * The registry never blocks: it is queried after the publication is paid and only sets the trust level (owner
 * confirmed or not). Applied when the listing goes to review and again when the analyst publishes it.
 */
public final class ListingPublicationPolicy {

    public static final String CONTENT_INCOMPLETE = "LISTING_CONTENT_INCOMPLETE";
    public static final String VEHICLE_DATA_INCOMPLETE = "LISTING_VEHICLE_DATA_INCOMPLETE";
    public static final String IDENTITY_LEVEL_REQUIRED = "LISTING_IDENTITY_LEVEL_REQUIRED";
    public static final String PHOTOS_INCOMPLETE = "LISTING_PHOTOS_INCOMPLETE";
    public static final String PHOTOS_TO_REPEAT = "LISTING_PHOTOS_TO_REPEAT";
    static final int REQUIRED_IDENTITY_RANK = 2;

    private ListingPublicationPolicy() {
    }

    public static Result evaluate(boolean contentComplete, boolean vehicleDataComplete, int identityRank,
                                  Collection<String> requiredSlots, Collection<String> presentSlots) {
        return evaluate(contentComplete, vehicleDataComplete, identityRank, requiredSlots, presentSlots, List.of());
    }

    /**
     * @param slotsToRepeat slots whose photo must be repeated (angle MISMATCH or rejected by the analyst)
     */
    public static Result evaluate(boolean contentComplete, boolean vehicleDataComplete, int identityRank,
                                  Collection<String> requiredSlots, Collection<String> presentSlots,
                                  Collection<String> slotsToRepeat) {
        List<String> violations = new ArrayList<>();
        if (!contentComplete) {
            violations.add(CONTENT_INCOMPLETE);
        }
        if (!vehicleDataComplete) {
            violations.add(VEHICLE_DATA_INCOMPLETE);
        }
        if (identityRank < REQUIRED_IDENTITY_RANK) {
            violations.add(IDENTITY_LEVEL_REQUIRED);
        }
        List<String> missingSlots = requiredSlots.stream()
                .filter(slot -> !presentSlots.contains(slot))
                .toList();
        if (!missingSlots.isEmpty()) {
            violations.add(PHOTOS_INCOMPLETE);
        }
        List<String> repeatSlots = List.copyOf(slotsToRepeat);
        if (!repeatSlots.isEmpty()) {
            violations.add(PHOTOS_TO_REPEAT);
        }
        return new Result(violations, missingSlots, repeatSlots);
    }
    /**
     * @param violations    violation codes in priority order; empty when the listing can be published
     * @param missingSlots  required photo slots without a photo
     * @param slotsToRepeat photo slots that must be repeated (angle MISMATCH or rejected by the analyst)
     */
    public record Result(List<String> violations, List<String> missingSlots, List<String> slotsToRepeat) {

        public Result(List<String> violations, List<String> missingSlots) {
            this(violations, missingSlots, List.of());
        }

        public boolean publishable() {
            return violations.isEmpty();
        }
    }
}
