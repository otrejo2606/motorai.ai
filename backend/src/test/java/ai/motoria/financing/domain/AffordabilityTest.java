package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-que-carro-me-alcanza: from the installment, the down payment and the term to the most expensive car. */
class AffordabilityTest {

    /** Zero rate keeps the arithmetic exact: the loan is the installment times the term. */
    private static LoanProduct product(String rate) {
        return LoanProduct.create(UUID.randomUUID(), new LoanTerms("Prendario", "CRC", new BigDecimal(rate),
                RateType.FIXED, new BigDecimal("20"), 12, 96, new BigDecimal("40"), BigDecimal.ZERO,
                new BigDecimal("1000000"), new BigDecimal("40000000"), 15, null, true, null));
    }

    private static Optional<Affordability.Limit> limit(String payment, String down, int term) {
        return Affordability.forProduct(product("0"), new BigDecimal(payment), new BigDecimal(down), term);
    }

    @Test
    void theMostExpensiveCarIsTheDownPaymentPlusTheLargestLoan() {
        Affordability.Limit limit = limit("200000", "3000000", 60).orElseThrow();
        assertEquals(new BigDecimal("15000000.00"), limit.maxPrice());
        assertEquals(new BigDecimal("12000000.00"), limit.loanAmount());
        assertEquals(new BigDecimal("200000.00"), limit.monthlyPayment());
    }

    @Test
    void theMinimumDownPaymentCapsThePrice() {
        // 20 % minimum: ₡2 000 000 of down payment is enough for a ₡10 000 000 car at most.
        Affordability.Limit limit = limit("200000", "2000000", 60).orElseThrow();
        assertEquals(new BigDecimal("10000000.00"), limit.maxPrice());
        assertEquals(new BigDecimal("8000000.00"), limit.loanAmount());
        assertEquals(new BigDecimal("133333.33"), limit.monthlyPayment());
    }

    @Test
    void theLoanIsCappedAtTheProductMaximum() {
        Affordability.Limit limit = limit("1000000", "20000000", 60).orElseThrow();
        assertEquals(new BigDecimal("40000000.00"), limit.loanAmount());
        assertEquals(new BigDecimal("60000000.00"), limit.maxPrice());
    }

    @Test
    void nothingWhenTheProductCannotFinance() {
        assertTrue(limit("200000", "3000000", 120).isEmpty(), "term out of the product range");
        assertTrue(limit("10000", "3000000", 60).isEmpty(), "loan under the product minimum");
        assertTrue(limit("200000", "0", 60).isEmpty(), "no down payment with a 20 % minimum");
        assertTrue(limit("0", "3000000", 60).isEmpty(), "no installment");
    }

    @Test
    void withInterestTheLoanIsTheInverseOfTheInstallment() {
        // ₡222 444,48 at 12 % for 60 months pays ₡10 000 000 (AmortizationTest). That installment is already rounded
        // to the cent (the exact one is 222 444,4768...), so the inverse gives ₡10 000 000,14: within one colón.
        Affordability.Limit limit = Affordability.forProduct(product("12"), new BigDecimal("222444.48"),
                new BigDecimal("5000000"), 60).orElseThrow();
        assertTrue(limit.loanAmount().compareTo(new BigDecimal("9999999")) > 0, limit.loanAmount().toPlainString());
        assertTrue(limit.loanAmount().compareTo(new BigDecimal("10000001")) < 0, limit.loanAmount().toPlainString());
        assertTrue(limit.monthlyPayment().compareTo(new BigDecimal("222444.48")) <= 0);
    }

    @Test
    void theOldestModelYearIsTheInverseOfTheAgeRule() {
        // 15 years at the end of a 72-month loan in 2026: a 2017 car ends at 15, a 2016 one at 16.
        assertEquals(Integer.valueOf(2017), Affordability.minModelYear(15, 72, 2026));
        // 61 months count as 6 years, like LoanProduct.issues.
        assertEquals(Integer.valueOf(2017), Affordability.minModelYear(15, 61, 2026));
        assertEquals(Integer.valueOf(2016), Affordability.minModelYear(15, 60, 2026));
        assertNull(Affordability.minModelYear(null, 72, 2026));
    }
}
