package ai.motoria.common.port;

import java.math.BigDecimal;

/**
 * Conversion to colones with the exchange rate in force (implemented by {@code financing}). Used where amounts of
 * several currencies are aggregated, such as the fiscal value statistics (add-valor-fiscal-estadisticas).
 */
public interface CurrencyConversionPort {

    /** Colones per dollar in force. */
    BigDecimal colonesPerDollar();

    /**
     * @return the amount in colones; null when the amount is null or the currency is not CRC nor USD
     */
    BigDecimal toColones(BigDecimal amount, String currency);
}
