package ai.motoria.assistedsale.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Commission of an assisted sale (add-plan-maestro-comercial D6), pure and unit tested:
 * <ol>
 *   <li>not attributable (no buyer introduced by Motoria, a previous contact of the seller, or closed outside the
 *       attribution window): 0 — a sale outside the service pays nothing;</li>
 *   <li>otherwise the rate on the final price, rounded to cents, kept between the minimum and the maximum;</li>
 *   <li>minus the credit (USD 29) when the seller already paid a verification of that car, never below 0.</li>
 * </ol>
 * Example: a private sale of USD 20,000 pays 200; with a paid verification, 171.
 */
public final class AssistedSaleCommission {

    private AssistedSaleCommission() {
    }

    /**
     * @param gross      rate on the price, after the minimum and the maximum (0 when not attributed)
     * @param credit     credit actually discounted
     * @param commission what is charged
     */
    public record Result(BigDecimal gross, BigDecimal credit, BigDecimal commission) {
    }

    public static Result compute(BigDecimal finalPrice, AssistedSaleTerms terms, boolean attributed,
                                 boolean creditApplies) {
        Objects.requireNonNull(terms);
        if (finalPrice == null || finalPrice.signum() <= 0) {
            throw new IllegalArgumentException("The final price must be positive");
        }
        if (!attributed) {
            return new Result(zero(), zero(), zero());
        }
        BigDecimal gross = finalPrice.multiply(terms.rate()).setScale(2, RoundingMode.HALF_UP);
        if (gross.compareTo(terms.minFee()) < 0) {
            gross = terms.minFee().setScale(2, RoundingMode.HALF_UP);
        }
        if (gross.compareTo(terms.maxFee()) > 0) {
            gross = terms.maxFee().setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal credit = creditApplies ? terms.credit().min(gross).setScale(2, RoundingMode.HALF_UP) : zero();
        return new Result(gross, credit, gross.subtract(credit));
    }

    /**
     * The final price in the currency of the fees: colones to dollars divide by the reference rate (colones per dollar)
     * and dollars to colones multiply; the same currency is kept.
     */
    public static BigDecimal toFeeCurrency(BigDecimal price, String priceCurrency, String feeCurrency,
                                           BigDecimal usdCrcRate) {
        if (priceCurrency.equals(feeCurrency)) {
            return price;
        }
        if (usdCrcRate == null || usdCrcRate.signum() <= 0) {
            throw new IllegalArgumentException("No exchange rate");
        }
        if ("CRC".equals(priceCurrency) && "USD".equals(feeCurrency)) {
            return price.divide(usdCrcRate, 2, RoundingMode.HALF_UP);
        }
        if ("USD".equals(priceCurrency) && "CRC".equals(feeCurrency)) {
            return price.multiply(usdCrcRate).setScale(2, RoundingMode.HALF_UP);
        }
        throw new IllegalArgumentException("Unsupported currency " + priceCurrency);
    }

    private static BigDecimal zero() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    }
}
