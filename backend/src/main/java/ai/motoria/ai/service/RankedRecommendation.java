package ai.motoria.ai.service;

import ai.motoria.ai.domain.RecommendationReason;
import ai.motoria.common.port.MarketListing;

import java.util.List;

/**
 * One listing ranked by {@link RecommendationRules}: its place, score and reasons in favour and against. The fair price
 * used is kept to explain the price reasons; {@code sponsored} is only a label for the buyer.
 */
public record RankedRecommendation(
        int rank,
        MarketListing listing,
        FairPriceEstimate fairPrice,
        double score,
        List<RecommendationReason> pros,
        List<RecommendationReason> cons) {

    public RankedRecommendation {
        pros = pros == null ? List.of() : List.copyOf(pros);
        cons = cons == null ? List.of() : List.copyOf(cons);
    }

    public boolean sponsored() {
        return listing.sponsored();
    }
}
