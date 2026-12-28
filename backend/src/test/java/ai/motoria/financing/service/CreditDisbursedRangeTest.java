package ai.motoria.financing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.financing.exception.FinancingErrorCodes;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** The disbursed amount the bank reports decides the commission: it must be close to the amount requested. */
class CreditDisbursedRangeTest {

    private static final BigDecimal LOAN = new BigDecimal("10000000");

    @Test
    void anAmountBetweenHalfAndOneHundredTenPercentIsAccepted() {
        assertDoesNotThrow(() -> CreditLeadService.requireDisbursedInRange(LOAN, new BigDecimal("5000000"), 50, 110));
        assertDoesNotThrow(() -> CreditLeadService.requireDisbursedInRange(LOAN, new BigDecimal("11000000"), 50, 110));
        assertDoesNotThrow(() -> CreditLeadService.requireDisbursedInRange(LOAN, new BigDecimal("9800000"), 50, 110));
    }

    @Test
    void anAmountFarFromTheRequestIsRefused() {
        BusinessRuleException inflated = assertThrows(BusinessRuleException.class,
                () -> CreditLeadService.requireDisbursedInRange(LOAN, new BigDecimal("11000000.01"), 50, 110));
        assertEquals(FinancingErrorCodes.CREDIT_FORMALIZATION_INVALID, inflated.getCode());
        assertThrows(BusinessRuleException.class,
                () -> CreditLeadService.requireDisbursedInRange(LOAN, new BigDecimal("4999999.99"), 50, 110));
        assertThrows(BusinessRuleException.class,
                () -> CreditLeadService.requireDisbursedInRange(LOAN, new BigDecimal("100000000"), 50, 110),
                "a typo of one zero");
        assertThrows(BusinessRuleException.class,
                () -> CreditLeadService.requireDisbursedInRange(null, new BigDecimal("1"), 50, 110));
    }
}
