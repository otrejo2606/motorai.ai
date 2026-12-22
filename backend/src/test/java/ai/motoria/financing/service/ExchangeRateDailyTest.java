package ai.motoria.financing.service;

import ai.motoria.common.port.ExchangeRatePort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** add-tipo-cambio-bccr: financing converts with the daily rate and falls back to the configured one without it. */
class ExchangeRateDailyTest {

    private static ExchangeRate rate(Optional<ExchangeRatePort.ReferenceRate> daily) {
        ExchangeRate rate = new ExchangeRate();
        rate.colonesPerDollar = new BigDecimal("505.00");
        rate.dailyRate = () -> daily;
        return rate;
    }

    @Test
    void usesTheDailyRateWhenLoaded() {
        ExchangeRate rate = rate(Optional.of(new ExchangeRatePort.ReferenceRate(LocalDate.of(2026, 12, 22),
                new BigDecimal("510.00"), "BCCR")));
        assertEquals(new BigDecimal("510.00"), rate.colonesPerDollar());
        assertEquals(new BigDecimal("5100000.00"), rate.convert(new BigDecimal("10000"), "USD", "CRC"));
        assertEquals(new BigDecimal("100.00"), rate.convert(new BigDecimal("51000"), "CRC", "USD"));
    }

    @Test
    void fallsBackToTheConfiguredRateWithoutDailyRate() {
        ExchangeRate rate = rate(Optional.empty());
        assertEquals(new BigDecimal("505.00"), rate.colonesPerDollar());
        assertEquals(new BigDecimal("5050000.00"), rate.convert(new BigDecimal("10000"), "USD", "CRC"));
    }
}
