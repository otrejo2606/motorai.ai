package ai.motoria.financing.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-estudio-crediticio D12: what each mode accrues, at the edges of the minimum and maximum, and the advance. */
class CommissionCalculatorTest {

    private static final CommissionCalculator.Terms PER_REQUEST = terms(RemunerationMode.PER_REQUEST);
    private static final CommissionCalculator.Terms PER_DISBURSEMENT = terms(RemunerationMode.PER_DISBURSEMENT);

    private static CommissionCalculator.Terms terms(RemunerationMode mode) {
        return new CommissionCalculator.Terms(mode, new BigDecimal("25"), new BigDecimal("0.85"), new BigDecimal("1.00"),
                new BigDecimal("100"), new BigDecimal("500"));
    }

    private static BigDecimal amount(CommissionCalculator.Terms terms, ProductKind kind, String base, String advance) {
        return CommissionCalculator.onFormalize(terms, kind, new BigDecimal(base),
                advance == null ? null : new BigDecimal(advance)).orElseThrow().amount();
    }

    @Test
    void perRequestAccruesTheAgreedFeeOnAcceptanceOnly() {
        CommissionCalculator.Accrual accrual = CommissionCalculator.onAccept(PER_REQUEST).orElseThrow();
        assertEquals(CommissionKind.REQUEST_FEE, accrual.kind());
        assertEquals(new BigDecimal("25.00"), accrual.amount());
        assertTrue(CommissionCalculator.onFormalize(PER_REQUEST, ProductKind.LOAN, new BigDecimal("20000"), null)
                .isEmpty(), "one mode active: no disbursement fee on a per-request agreement");
        assertTrue(CommissionCalculator.onAccept(PER_DISBURSEMENT).isEmpty());
    }

    @Test
    void perDisbursementIsThePercentageOfTheLoan() {
        // Plan maestro: 0.85 % of USD 20 000 is USD 170.
        assertEquals(new BigDecimal("170.00"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "20000", null));
    }

    @Test
    void theMinimumApplies() {
        assertEquals(new BigDecimal("100.00"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "5000", null),
                "42.50 goes up to the minimum");
        assertEquals(new BigDecimal("100.00"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "11764.71", null),
                "exactly on the minimum");
        assertEquals(new BigDecimal("100.01"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "11765.88", null),
                "one cent above the minimum");
    }

    @Test
    void theMaximumApplies() {
        assertEquals(new BigDecimal("500.00"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "58823.53", null),
                "exactly on the maximum");
        assertEquals(new BigDecimal("499.99"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "58822.35", null));
        assertEquals(new BigDecimal("500.00"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "150000", null),
                "1275 goes down to the maximum");
    }

    @Test
    void withoutBoundsThePercentageIsKept() {
        CommissionCalculator.Terms open = new CommissionCalculator.Terms(RemunerationMode.PER_DISBURSEMENT,
                new BigDecimal("25"), new BigDecimal("0.85"), new BigDecimal("1"), null, null);
        assertEquals(new BigDecimal("42.50"), amount(open, ProductKind.LOAN, "5000", null));
    }

    @Test
    void leasingUsesItsOwnPercentage() {
        CommissionCalculator.Accrual accrual = CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LEASING,
                new BigDecimal("20000"), null).orElseThrow();
        assertEquals(CommissionKind.LEASING_FEE, accrual.kind());
        assertEquals(new BigDecimal("1.00"), accrual.ratePct());
        assertEquals(new BigDecimal("200.00"), accrual.amount());
    }

    @Test
    void leasingHasTheSameMinimumAndMaximumPerQualifiedRequest() {
        CommissionCalculator.Accrual small = CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LEASING,
                new BigDecimal("4000"), null).orElseThrow();
        CommissionCalculator.Accrual large = CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LEASING,
                new BigDecimal("90000"), null).orElseThrow();
        assertEquals(new BigDecimal("100.00"), small.amount(), "USD 100 minimum, as a loan");
        assertEquals(new BigDecimal("500.00"), large.amount(), "USD 500 maximum, as a loan");
    }

    @Test
    void anAdvanceAlreadyAccruedIsDiscounted() {
        CommissionCalculator.Accrual accrual = CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LOAN,
                new BigDecimal("20000"), new BigDecimal("25")).orElseThrow();
        assertEquals(new BigDecimal("170.00"), accrual.gross());
        assertEquals(new BigDecimal("25.00"), accrual.advanceDeducted());
        assertEquals(new BigDecimal("145.00"), accrual.amount());
        assertEquals(new BigDecimal("75.00"), amount(PER_DISBURSEMENT, ProductKind.LOAN, "5000", "25"),
                "the minimum applies before the advance is discounted");
    }

    @Test
    void anAdvanceLargerThanTheFeeLeavesZeroNeverNegative() {
        CommissionCalculator.Accrual accrual = CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LOAN,
                new BigDecimal("5000"), new BigDecimal("130")).orElseThrow();
        assertEquals(new BigDecimal("100.00"), accrual.advanceDeducted());
        assertEquals(new BigDecimal("0.00"), accrual.amount());
    }

    @Test
    void nothingWithoutABase() {
        assertTrue(CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LOAN, BigDecimal.ZERO, null).isEmpty());
        assertTrue(CommissionCalculator.onFormalize(PER_DISBURSEMENT, ProductKind.LOAN, null, null).isEmpty());
    }
}
