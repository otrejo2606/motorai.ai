package ai.motoria.assistedsale.domain;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Terms the seller accepts, copied into the request so a later change of configuration never changes what was agreed.
 *
 * @param rate   share of the final price (0.01 = 1 %)
 * @param minFee minimum commission, in {@code currency}
 * @param maxFee maximum commission, in {@code currency}
 * @param credit discounted when the seller already paid a verification of that car
 */
public record AssistedSaleTerms(String version, BigDecimal rate, BigDecimal minFee, BigDecimal maxFee, String currency,
                                int attributionDays, BigDecimal credit) {

    public AssistedSaleTerms {
        Objects.requireNonNull(version);
        Objects.requireNonNull(currency);
        if (rate == null || rate.signum() <= 0 || rate.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("The rate must be between 0 and 1");
        }
        if (minFee == null || maxFee == null || minFee.signum() < 0 || maxFee.compareTo(minFee) < 0) {
            throw new IllegalArgumentException("Invalid minimum or maximum");
        }
        if (attributionDays <= 0) {
            throw new IllegalArgumentException("The attribution window must be positive");
        }
        if (credit == null || credit.signum() < 0) {
            throw new IllegalArgumentException("Invalid credit");
        }
    }
}
