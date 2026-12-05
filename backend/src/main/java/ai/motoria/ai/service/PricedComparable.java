package ai.motoria.ai.service;

import ai.motoria.common.port.DamageSummary;
import ai.motoria.common.port.MarketListing;

/**
 * A comparable listing with the damages of its inspection, or null damages when it has no valid certificate (unknown).
 */
public record PricedComparable(MarketListing listing, DamageSummary damage) {
}
