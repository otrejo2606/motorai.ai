package ai.motoria.financing.service;

import ai.motoria.common.port.CurrencyConversionPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;

/**
 * Conversion to colones for other modules with the exchange rate of {@link ExchangeRate} (add-valor-fiscal-estadisticas).
 */
@ApplicationScoped
public class CurrencyConversionAdapter implements CurrencyConversionPort {

    @Inject
    ExchangeRate exchangeRate;

    @Override
    public BigDecimal colonesPerDollar() {
        return exchangeRate.colonesPerDollar();
    }

    @Override
    public BigDecimal toColones(BigDecimal amount, String currency) {
        if (amount == null || currency == null || !("CRC".equals(currency) || "USD".equals(currency))) {
            return null;
        }
        return exchangeRate.convert(amount, currency, "CRC");
    }
}
