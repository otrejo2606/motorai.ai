package ai.motoria.financing.service;

import ai.motoria.common.port.ExchangeRatePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Reference rate to compare a product in another currency (add-estudio-crediticio D6). Since add-tipo-cambio-bccr it is
 * the daily BCCR reference rate in force ({@link ExchangeRatePort}); the configured value is only the fallback when no
 * daily rate is loaded. It is still not the bank's rate: the bank applies its own when it formalizes the loan. The
 * commissions and settlement lines keep the rate they used (frozen), so a new daily rate never recalculates them.
 */
@ApplicationScoped
public class ExchangeRate {

    @ConfigProperty(name = "motoria.financing.usd-crc-rate", defaultValue = "505.00")
    BigDecimal colonesPerDollar;

    @Inject
    ExchangeRatePort dailyRate;

    public BigDecimal colonesPerDollar() {
        return dailyRate == null ? colonesPerDollar : dailyRate.colonesPerDollarOr(colonesPerDollar);
    }

    public BigDecimal convert(BigDecimal amount, String from, String to) {
        return convert(amount, from, to, colonesPerDollar());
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
