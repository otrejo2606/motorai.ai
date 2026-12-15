package ai.motoria.financing.service;

import ai.motoria.financing.domain.CapacityResult;
import ai.motoria.financing.domain.DebtCapacity.Budget;
import ai.motoria.financing.domain.LoanProduct;
import ai.motoria.financing.domain.LoanTerms;
import ai.motoria.financing.domain.RateType;
import ai.motoria.financing.dto.FinancingViews.SimulationOption;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreditSimulatorTest {

    private static final BigDecimal PRICE = new BigDecimal("11450000");

    private static LoanProduct product() {
        return LoanProduct.create(UUID.randomUUID(), new LoanTerms("Prendario", "CRC", new BigDecimal("12"),
                RateType.FIXED, new BigDecimal("20"), 12, 96, new BigDecimal("40"), BigDecimal.ONE, null, null, null,
                null, true, null));
    }

    @Test
    void withoutAProfileThereIsNoCapacity() {
        SimulationOption option = CreditSimulator.simulate(product(), "Banco", PRICE, new BigDecimal("2290000"), 60,
                2019, 2026, null, null);
        assertNull(option.capacity());
        assertEquals(new BigDecimal("9160000.00"), option.loanAmount());
        assertEquals(new BigDecimal("91600.00"), option.originationFee());
        assertTrue(option.issues().isEmpty());
        assertEquals(0, option.totalPaid().compareTo(option.loanAmount().add(option.totalInterest())
                .add(option.originationFee())));
    }

    @Test
    void anInstallmentAboveTheBudgetSuggestsADownPayment() {
        Budget tight = new Budget(new BigDecimal("600000"), new BigDecimal("350000"), new BigDecimal("50000"));
        SimulationOption option = CreditSimulator.simulate(product(), "Banco", PRICE, new BigDecimal("2290000"), 60,
                2019, 2026, tight, 24);
        assertEquals(CapacityResult.EXCEEDS, option.capacity().result());
        // 40% of 600 000 minus 50 000 = 190 000; the budget leaves 200 000: the ratio wins.
        assertEquals(new BigDecimal("190000.00"), option.capacity().maxPayment());
        BigDecimal suggested = option.capacity().suggestedDownPayment();
        assertNotNull(suggested);
        // With the suggested down payment the installment fits.
        SimulationOption retry = CreditSimulator.simulate(product(), "Banco", PRICE, suggested, 60, 2019, 2026, tight,
                24);
        assertTrue(retry.capacity().result() != CapacityResult.EXCEEDS, retry.capacity().toString());
    }

    @Test
    void exchangeRateConvertsBothWays() {
        BigDecimal rate = new BigDecimal("505");
        assertEquals(new BigDecimal("20000.00"), ExchangeRate.convert(new BigDecimal("10100000"), "CRC", "USD", rate));
        assertEquals(new BigDecimal("10100000.00"), ExchangeRate.convert(new BigDecimal("20000"), "USD", "CRC", rate));
        assertEquals(new BigDecimal("5"), ExchangeRate.convert(new BigDecimal("5"), "CRC", "CRC", rate));
    }
}
