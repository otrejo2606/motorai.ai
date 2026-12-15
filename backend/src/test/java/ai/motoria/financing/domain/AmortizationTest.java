package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AmortizationTest {

    private static final BigDecimal TEN_MILLION = new BigDecimal("10000000");

    @Test
    void frenchInstallmentMatchesTheKnownValue() {
        // ₡10 000 000 at 12% a year (1% a month) for 60 months: the exact value is ₡222 444,48.
        assertEquals(new BigDecimal("222444.48"), Amortization.payment(TEN_MILLION, new BigDecimal("12"), 60));
    }

    @Test
    void zeroRateSplitsTheLoanEvenly() {
        assertEquals(new BigDecimal("200000.00"), Amortization.payment(TEN_MILLION, BigDecimal.ZERO, 50));
    }

    @Test
    void theScheduleEndsAtZeroAndAddsUp() {
        Amortization.Schedule schedule = Amortization.schedule(TEN_MILLION, new BigDecimal("9.95"), 72);
        assertEquals(72, schedule.rows().size());
        Amortization.Row last = schedule.rows().get(71);
        assertEquals(0, last.balance().signum());
        BigDecimal principal = schedule.rows().stream().map(Amortization.Row::principal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, principal.compareTo(TEN_MILLION));
        assertEquals(0, schedule.totalPaid().compareTo(TEN_MILLION.add(schedule.totalInterest())));
        // The first month pays the most interest.
        assertTrue(schedule.rows().get(0).interest().compareTo(last.interest()) > 0);
        // Interest of the first month: 10 000 000 × 9.95% / 12.
        assertEquals(new BigDecimal("82916.67"), schedule.rows().get(0).interest());
    }

    @Test
    void maxLoanIsTheInverseOfThePayment() {
        BigDecimal payment = Amortization.payment(TEN_MILLION, new BigDecimal("12"), 60);
        BigDecimal loan = Amortization.maxLoan(payment, new BigDecimal("12"), 60);
        assertTrue(loan.subtract(TEN_MILLION).abs().compareTo(BigDecimal.ONE) <= 0, loan.toPlainString());
        assertEquals(0, Amortization.maxLoan(BigDecimal.ZERO, new BigDecimal("12"), 60).signum());
    }

    @Test
    void rejectsImpossibleTerms() {
        assertThrows(IllegalArgumentException.class, () -> Amortization.payment(TEN_MILLION, BigDecimal.ONE, 0));
        assertThrows(IllegalArgumentException.class, () -> Amortization.payment(TEN_MILLION, BigDecimal.ONE, 121));
        assertThrows(IllegalArgumentException.class,
                () -> Amortization.payment(TEN_MILLION, new BigDecimal("-1"), 12));
    }
}
