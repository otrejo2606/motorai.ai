package ai.motoria.financing.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Reference rate to compare a product in another currency (add-estudio-crediticio D6). It is a configured value, not
 * the bank's rate of the day: the bank applies its own when it formalizes the loan.
 */
@ApplicationScoped
public class ExchangeRate {

    @ConfigProperty(name = "motoria.financing.usd-crc-rate", defaultValue = "505.00")
    BigDecimal colonesPerDollar;

    public BigDecimal colonesPerDollar() {
        return colonesPerDollar;
    }

    public BigDecimal convert(BigDecimal amount, String from, String to) {
        return convert(amount, from, to, colonesPerDollar);
    }

    static BigDecimal convert(BigDecimal amount, String from, String to, BigDecimal colonesPerDollar) {
        if (amount == null || from.equals(to)) {
            return amount;
        }
        if ("USD".equals(from) && "CRC".equals(to)) {
            return amount.multiply(colonesPerDollar).setScale(2, RoundingMode.HALF_UP);
        }
        if ("CRC".equals(from) && "USD".equals(to)) {
            return amount.divide(colonesPerDollar, 2, RoundingMode.HALF_UP);
        }
        throw new IllegalArgumentException("Unsupported currencies " + from + " -> " + to);
    }
}
