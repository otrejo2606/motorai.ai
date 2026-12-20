package ai.motoria.coverage.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Life of a claim case (add-respaldo-aliados, design D4). REJECTED goes back to IN_REVIEW only through the buyer's single
 * review request ({@link ClaimCase#requestReview}).
 */
public enum ClaimStatus {
    REPORTED,
    IN_REVIEW,
    DIAGNOSIS,
    QUOTED,
    AUTHORIZED,
    PARTIALLY_AUTHORIZED,
    REJECTED,
    IN_REPAIR,
    REPAIRED,
    PAID,
    CLOSED;

    private static final Map<ClaimStatus, Set<ClaimStatus>> NEXT = new EnumMap<>(ClaimStatus.class);

    static {
        NEXT.put(REPORTED, EnumSet.of(IN_REVIEW, REJECTED));
        NEXT.put(IN_REVIEW, EnumSet.of(DIAGNOSIS, REJECTED));
        NEXT.put(DIAGNOSIS, EnumSet.of(QUOTED, REJECTED));
        NEXT.put(QUOTED, EnumSet.of(AUTHORIZED, PARTIALLY_AUTHORIZED, REJECTED));
        NEXT.put(AUTHORIZED, EnumSet.of(IN_REPAIR));
        NEXT.put(PARTIALLY_AUTHORIZED, EnumSet.of(IN_REPAIR, CLOSED));
        NEXT.put(REJECTED, EnumSet.of(CLOSED));
        NEXT.put(IN_REPAIR, EnumSet.of(REPAIRED));
        NEXT.put(REPAIRED, EnumSet.of(PAID));
        NEXT.put(PAID, EnumSet.of(CLOSED));
        NEXT.put(CLOSED, EnumSet.noneOf(ClaimStatus.class));
    }

    public boolean canMoveTo(ClaimStatus to) {
        return NEXT.get(this).contains(to);
    }

    public boolean isDecision() {
        return this == AUTHORIZED || this == PARTIALLY_AUTHORIZED || this == REJECTED;
    }

    public boolean isOpen() {
        return this != CLOSED;
    }
}
