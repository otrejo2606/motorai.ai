package ai.motoria.ai.service;

import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.domain.PricePosition;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Result of {@link FairPriceModel} (add-comparador-precio, design D4). {@code low}, {@code center}, {@code high},
 * {@code position} and {@code deviation} are null exactly when the status has no range; {@code confidence} is always
 * present (0 without range), so no figure is ever given without its confidence.
 *
 * @param deviation          (price - center) / center, signed fraction
 * @param referenceWeight    weight of the reference prices in the center (0 to 1)
 * @param comparableIds      own comparables used (traceability in ai_inference)
 * @param referenceRefs      reference prices used
 * @param referenceSources   declared sources of the reference prices used (crautos, a list of the ADMIN...), so the
 *                           explanation says where the estimate comes from
 */
public record FairPriceEstimate(
        PriceEstimateStatus status,
        String currency,
        BigDecimal price,
        BigDecimal low,
        BigDecimal center,
        BigDecimal high,
        BigDecimal confidence,
        ConfidenceLevel confidenceLevel,
        PricePosition position,
        BigDecimal deviation,
        int ownComparables,
        int soldComparables,
        int referenceCount,
        BigDecimal referenceWeight,
        List<PriceFactor> factors,
        List<UUID> comparableIds,
        List<String> referenceRefs,
        List<String> referenceSources) {

    public FairPriceEstimate {
        factors = factors == null ? List.of() : List.copyOf(factors);
        comparableIds = comparableIds == null ? List.of() : List.copyOf(comparableIds);
        referenceRefs = referenceRefs == null ? List.of() : List.copyOf(referenceRefs);
        referenceSources = referenceSources == null ? List.of() : List.copyOf(referenceSources);
    }

    /** Without the sources of the reference prices (older callers and tests). */
    public FairPriceEstimate(PriceEstimateStatus status, String currency, BigDecimal price, BigDecimal low,
                             BigDecimal center, BigDecimal high, BigDecimal confidence, ConfidenceLevel confidenceLevel,
                             PricePosition position, BigDecimal deviation, int ownComparables, int soldComparables,
                             int referenceCount, BigDecimal referenceWeight, List<PriceFactor> factors,
                             List<UUID> comparableIds, List<String> referenceRefs) {
        this(status, currency, price, low, center, high, confidence, confidenceLevel, position, deviation,
                ownComparables, soldComparables, referenceCount, referenceWeight, factors, comparableIds, referenceRefs,
                List.of());
    }
}
