package ai.motoria.common.port;

import java.math.BigDecimal;

/**
 * Expected relation between the market value and the fiscal value of similar vehicles (add-valor-fiscal-estadisticas,
 * D5): aggregated over at least the minimum number of samples, never one vehicle's value.
 *
 * @param scope        group the figures come from: BRAND_MODEL_YEAR, BRAND_MODEL or BRAND
 * @param marketSource market value used (closing prices first, published prices otherwise)
 * @param samples      vehicles in the group
 * @param medianRatio  median of market value / fiscal value
 * @param p25Ratio     25th percentile of that ratio
 * @param p75Ratio     75th percentile of that ratio
 */
public record FiscalDeviation(String scope, MarketPriceSource marketSource, int samples, BigDecimal medianRatio,
                              BigDecimal p25Ratio, BigDecimal p75Ratio) {
}
