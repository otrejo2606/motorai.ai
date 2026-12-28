package ai.motoria.listing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Price of a listing in both currencies of the platform (audit finding 5): the search orders by {@code colones} and
 * filters a price range by the column of the currency the buyer chose, so a listing in colones and one in dollars are
 * compared by value and not by the bare amount. The published price never changes: the amount in the listing's own
 * currency is the price itself, only the other one is converted.
 *
 * @param colones          price in CRC; null when the price or the currency is unknown
 * @param dollars          price in USD; null when the price or the currency is unknown
 * @param colonesPerDollar rate used for the conversion; null when nothing was converted
 */
public record NormalizedPrice(BigDecimal colones, BigDecimal dollars, BigDecimal colonesPerDollar) {

    public static final String CRC = "CRC";
    public static final String USD = "USD";

    static final NormalizedPrice UNKNOWN = new NormalizedPrice(null, null, null);

    /**
     * @param colonesPerDollar reference rate in force; without a positive rate nothing can be normalized
     */
    public static NormalizedPrice of(BigDecimal price, String currency, BigDecimal colonesPerDollar) {
        if (price == null || currency == null || colonesPerDollar == null || colonesPerDollar.signum() <= 0) {
            return UNKNOWN;
        }
        BigDecimal rate = colonesPerDollar.setScale(4, RoundingMode.HALF_UP);
        BigDecimal amount = price.setScale(2, RoundingMode.HALF_UP);
        if (CRC.equals(currency)) {
            return new NormalizedPrice(amount, amount.divide(rate, 2, RoundingMode.HALF_UP), rate);
        }
        if (USD.equals(currency)) {
            return new NormalizedPrice(amount.multiply(rate).setScale(2, RoundingMode.HALF_UP), amount, rate);
        }
        return UNKNOWN;
    }
}
