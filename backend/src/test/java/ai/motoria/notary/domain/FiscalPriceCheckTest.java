package ai.motoria.notary.domain;

import ai.motoria.common.port.FiscalDeviation;
import ai.motoria.common.port.MarketPriceSource;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Notice of an agreed price far below the fiscal value (add-valor-fiscal-estadisticas, D5).
 */
class FiscalPriceCheckTest {

    private static final BigDecimal FLOOR = new BigDecimal("0.5");
    private static final Optional<FiscalDeviation> SIMILAR = Optional.of(new FiscalDeviation("BRAND_MODEL",
            MarketPriceSource.CLOSING, 7, new BigDecimal("1.25"), new BigDecimal("1.05"), new BigDecimal("1.4")));

    @Test
    void withoutBothAmountsThereIsNoCheck() {
        assertNull(FiscalPriceCheck.evaluate(null, new BigDecimal("10000000"), SIMILAR, FLOOR));
        assertNull(FiscalPriceCheck.evaluate(new BigDecimal("10000000"), null, SIMILAR, FLOOR));
    }

    @Test
    void belowTheFiscalValueAndTheSimilarVehiclesWarns() {
        FiscalPriceCheck check = FiscalPriceCheck.evaluate(new BigDecimal("8000000"), new BigDecimal("10000000"),
                SIMILAR, FLOOR);

        assertEquals(FiscalPriceCheck.BELOW_EXPECTED, check.status());
        assertEquals(new BigDecimal("0.8000"), check.ratio());
        assertEquals(7, check.samples());
        assertTrue(check.warns());
    }

    @Test
    void aPriceInLineWithSimilarVehiclesDoesNotWarn() {
        FiscalPriceCheck above = FiscalPriceCheck.evaluate(new BigDecimal("12000000"), new BigDecimal("10000000"),
                SIMILAR, FLOOR);
        FiscalPriceCheck withoutStatistics = FiscalPriceCheck.evaluate(new BigDecimal("8000000"),
                new BigDecimal("10000000"), Optional.empty(), FLOOR);

        assertFalse(above.warns());
        assertFalse(withoutStatistics.warns());
        assertNull(withoutStatistics.expectedMedianRatio());
    }

    @Test
    void belowTheConfiguredShareWarnsEvenWithoutStatistics() {
        FiscalPriceCheck check = FiscalPriceCheck.evaluate(new BigDecimal("4000000"), new BigDecimal("10000000"),
                Optional.empty(), FLOOR);

        assertEquals(FiscalPriceCheck.BELOW_FLOOR, check.status());
    }
}
