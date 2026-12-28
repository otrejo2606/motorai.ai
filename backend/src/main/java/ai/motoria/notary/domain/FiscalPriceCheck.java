package ai.motoria.notary.domain;

import ai.motoria.common.port.FiscalDeviation;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Notice for the notary when the agreed price is far below the fiscal value (add-valor-fiscal-estadisticas, D5). It is
 * only a notice to review the amounts: it blocks nothing and states no tax rule. Two reasons:
 * <ul>
 *   <li>BELOW_FLOOR: the price is below a configured share of the fiscal value
 *       (motoria.notary.fiscal-warning.min-ratio);</li>
 *   <li>BELOW_EXPECTED: the price is below the fiscal value and below the 25th percentile of the market / fiscal ratio
 *       of similar vehicles (aggregated statistics with the minimum of samples).</li>
 * </ul>
 * Only the notary and the backoffice see it.
 *
 * @param status              OK, BELOW_FLOOR or BELOW_EXPECTED
 * @param ratio               agreed price / fiscal value
 * @param expectedMedianRatio median ratio of similar vehicles; null without statistics
 * @param expectedP25Ratio    25th percentile of that ratio; null without statistics
 * @param samples             vehicles behind the expected ratio; null without statistics
 * @param scope               group of the expected ratio (BRAND_MODEL_YEAR, BRAND_MODEL, BRAND); null without statistics
 */
public record FiscalPriceCheck(String status, BigDecimal ratio, BigDecimal expectedMedianRatio,
                               BigDecimal expectedP25Ratio, Integer samples, String scope) {

    public static final String OK = "OK";
    public static final String BELOW_FLOOR = "BELOW_FLOOR";
    public static final String BELOW_EXPECTED = "BELOW_EXPECTED";

    /**
     * @return null when the agreed price or the fiscal value is missing
     */
    public static FiscalPriceCheck evaluate(BigDecimal agreedPrice, BigDecimal fiscalValue,
                                            Optional<FiscalDeviation> expected, BigDecimal floorRatio) {
        if (agreedPrice == null || fiscalValue == null || agreedPrice.signum() <= 0 || fiscalValue.signum() <= 0) {
            return null;
        }
        BigDecimal ratio = agreedPrice.divide(fiscalValue, MathContext.DECIMAL64).setScale(4, RoundingMode.HALF_UP);
        FiscalDeviation deviation = expected == null ? null : expected.orElse(null);
        String status = OK;
        if (floorRatio != null && ratio.compareTo(floorRatio) < 0) {
            status = BELOW_FLOOR;
        } else if (deviation != null && ratio.compareTo(BigDecimal.ONE) < 0
                && ratio.compareTo(deviation.p25Ratio()) < 0) {
            status = BELOW_EXPECTED;
        }
        return deviation == null ? new FiscalPriceCheck(status, ratio, null, null, null, null)
                : new FiscalPriceCheck(status, ratio, deviation.medianRatio(), deviation.p25Ratio(), deviation.samples(),
                        deviation.scope());
    }

    public boolean warns() {
        return !OK.equals(status);
    }
}
