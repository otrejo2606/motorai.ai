package ai.motoria.ai.service;

import java.time.Instant;
import java.util.UUID;

/**
 * A fair price as delivered: the estimate, the ai_inference row that records it and when it was computed. Kept in the
 * {@code fair-price} cache, so every view inside the cache window shows the same recorded estimate.
 */
public record FairPriceResult(
        UUID listingId,
        UUID inferenceId,
        FairPriceEstimate estimate,
        int minComparables,
        Instant computedAt) {
}
