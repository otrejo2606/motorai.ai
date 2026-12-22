package ai.motoria.financing.domain;

import ai.motoria.financing.domain.LoanComparison.Evaluation;
import ai.motoria.financing.domain.LoanComparison.Input;
import ai.motoria.financing.domain.LoanComparison.Reason;
import ai.motoria.financing.domain.LoanComparison.Sort;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-comparador-credito D2: qualification and its reasons, installment, total cost, order and savings. */
class LoanComparisonTest {

    private static final BigDecimal PRICE = new BigDecimal("18500000");
    private static final BigDecimal DOWN = new BigDecimal("3700000");
    private static final BigDecimal TRANSFER = new BigDecimal("450000");
    private static final BigDecimal TBP = new BigDecimal("4.03");

    private static LoanProduct product(String name, String currency, String rate, RateType type, String minDown,
                                       int maxTerm, String fee, ProductKind kind, ProductConditions conditions) {
        return LoanProduct.create(UUID.randomUUID(), new LoanTerms(name, currency, new BigDecimal(rate), type,
                new BigDecimal(minDown), 12, maxTerm, new BigDecimal("40"), new BigDecimal(fee), null, null, 20, null,
                true, null, kind, conditions));
    }

    private static ProductConditions fixedThenTbp(int years, String margin, boolean transfer) {
        return new ProductConditions(years, ReferenceRateCode.TBP, new BigDecimal(margin), transfer,
                InsuranceMode.INSURANCE_FREE_CHOICE, null, null, null, null);
    }

    static final LoanProduct AUSTRAL = product("Crédito Auto Usado", "CRC", "9.25", RateType.FIXED, "20", 96, "1.5",
            ProductKind.LOAN, fixedThenTbp(3, "4.5", true));
    static final LoanProduct PACIFICO = product("Leasing Financiero", "CRC", "10.5", RateType.VARIABLE, "10", 96,
            "1", ProductKind.LEASING, new ProductConditions(null, ReferenceRateCode.TBP, new BigDecimal("4"), false,
                    null, null, null, new BigDecimal("1"), null));
    static final LoanProduct CORDILLERA = product("Préstamo Vehicular Plus", "CRC", "11.75", RateType.FIXED, "15", 96,
            "0", ProductKind.LOAN, new ProductConditions(null, null, null, true, InsuranceMode.BANK_INSURER,
                    new BigDecimal("3"), 3, null, null));
    static final LoanProduct NORTE = product("Auto Express", "CRC", "8.9", RateType.FIXED, "30", 96, "2",
            ProductKind.LOAN, fixedThenTbp(2, "4.25", false));
    static final LoanProduct DOLARES = product("Prendario en dólares", "USD", "7.5", RateType.FIXED, "20", 84, "1",
            ProductKind.LOAN, null);

    private static Input input(BigDecimal down, int term) {
        return new Input("CRC", PRICE, down, term, 2016, 2026, TRANSFER);
    }

    private static Evaluation evaluate(LoanProduct product, Input input) {
        return LoanComparison.evaluate(product, "Banco " + product.getName(), input, TBP);
    }

    @Test
    void aProductBelowItsMinimumDownPaymentSaysWhyAndHowToQualify() {
        Evaluation norte = evaluate(NORTE, input(DOWN, 72));
        assertFalse(norte.qualifies());
        assertEquals(List.of(Reason.DOWN_PAYMENT_TOO_LOW), norte.reasons());
        assertNotNull(norte.suggestion());
        assertEquals(new BigDecimal("30"), norte.suggestion().downPaymentPct());
        assertEquals(new BigDecimal("5550000.00"), norte.suggestion().downPayment());
        assertEquals(72, norte.suggestion().termMonths());
        // The installment with 30 %: the initial rate on 12 950 000.
        assertEquals(Amortization.payment(new BigDecimal("12950000"), new BigDecimal("8.9"), 72),
                norte.suggestion().monthlyPayment());
        Evaluation retry = evaluate(NORTE, input(norte.suggestion().downPayment(), 72));
        assertTrue(retry.qualifies());
    }

    @Test
    void termAgeAndCurrencyAreReasonsWithTheirCorrection() {
        LoanProduct short60 = product("Corto", "CRC", "10", RateType.FIXED, "10", 60, "0", ProductKind.LOAN, null);
        Evaluation term = evaluate(short60, input(DOWN, 72));
        assertEquals(List.of(Reason.TERM_OUT_OF_RANGE), term.reasons());
        assertEquals(60, term.suggestion().termMonths());

        // A 2016 car in 2026 is 10 years old; at 15 years maximum it can take up to 60 months.
        LoanProduct upTo15 = LoanProduct.create(UUID.randomUUID(), new LoanTerms("Hasta 15 años", "CRC",
                new BigDecimal("9"), RateType.FIXED, new BigDecimal("10"), 12, 96, new BigDecimal("40"),
                BigDecimal.ZERO, null, null, 15, null, true, null));
        Evaluation age = evaluate(upTo15, input(DOWN, 96));
        assertEquals(List.of(Reason.VEHICLE_TOO_OLD), age.reasons());
        assertEquals(60, age.suggestion().termMonths());

        Input inDollars = new Input("CRC", new BigDecimal("36633.66"), new BigDecimal("7326.73"), 72, 2016, 2026,
                new BigDecimal("891.09"));
        Evaluation currency = LoanComparison.evaluate(DOLARES, "Banco", inDollars, null);
        assertEquals(List.of(Reason.CURRENCY_MISMATCH), currency.reasons());
        assertEquals("USD", currency.suggestion().currency());
    }

    @Test
    void theInstallmentUsesTheInitialRateAndTheTotalAddsFeeTransferAndPurchaseOption() {
        Evaluation cordillera = evaluate(CORDILLERA, input(DOWN, 72));
        assertTrue(cordillera.qualifies());
        BigDecimal loan = new BigDecimal("14800000.00");
        assertEquals(loan, cordillera.loanAmount());
        assertEquals(Amortization.payment(loan, new BigDecimal("11.75"), 72), cordillera.monthlyPayment());
        // Transfer included and no fee: the total is the installments.
        assertEquals(0, cordillera.transferAdded().signum());
        assertEquals(Amortization.schedule(loan, new BigDecimal("11.75"), 72).totalPaid(), cordillera.totalCost());

        Evaluation austral = evaluate(AUSTRAL, input(DOWN, 72));
        assertEquals(Amortization.payment(loan, new BigDecimal("9.25"), 72), austral.monthlyPayment());
        assertEquals(new BigDecimal("8.53"), austral.laterRate());
        assertNotNull(austral.cost().laterPayment());
        assertEquals(new BigDecimal("222000.00"), austral.originationFee());
        assertEquals(austral.cost().installmentsTotal().add(new BigDecimal("222000.00")), austral.totalCost());

        Evaluation pacifico = evaluate(PACIFICO, input(DOWN, 72));
        assertEquals(new BigDecimal("450000.00"), pacifico.transferAdded());
        assertEquals(new BigDecimal("185000.00"), pacifico.purchaseOption());
        assertNull(pacifico.laterRate());
        assertEquals(pacifico.cost().installmentsTotal().add(new BigDecimal("148000.00"))
                .add(new BigDecimal("450000.00")).add(new BigDecimal("185000.00")), pacifico.totalCost());
    }

    @Test
    void qualifyingOffersComeFirstByTheCriterionAndSavingsCompareTheirTotals() {
        Input input = input(DOWN, 72);
        List<Evaluation> all = List.of(evaluate(NORTE, input), evaluate(CORDILLERA, input), evaluate(PACIFICO, input),
                evaluate(AUSTRAL, input));
        List<Evaluation> byCost = LoanComparison.rank(all, Sort.TOTAL_COST, Evaluation::totalCost,
                Evaluation::monthlyPayment);
        assertEquals(NORTE, byCost.get(3).product());
        for (int i = 1; i < 3; i++) {
            assertTrue(byCost.get(i - 1).totalCost().compareTo(byCost.get(i).totalCost()) <= 0);
        }
        List<Evaluation> byRate = LoanComparison.rank(all, Sort.RATE, Evaluation::totalCost,
                Evaluation::monthlyPayment);
        assertEquals(List.of(AUSTRAL, PACIFICO, CORDILLERA, NORTE), byRate.stream().map(Evaluation::product).toList());
        List<Evaluation> byDown = LoanComparison.rank(all, Sort.MIN_DOWN_PAYMENT, Evaluation::totalCost,
                Evaluation::monthlyPayment);
        assertEquals(PACIFICO, byDown.get(0).product());

        BigDecimal max = byCost.subList(0, 3).stream().map(Evaluation::totalCost).max(BigDecimal::compareTo)
                .orElseThrow();
        assertEquals(max.subtract(byCost.get(0).totalCost()), LoanComparison.savings(all));
        assertEquals(0, LoanComparison.savings(List.of(evaluate(CORDILLERA, input))).signum());
    }

    @Test
    void withoutAConfiguredReferenceTheLaterRateKeepsTheInitialOne() {
        Evaluation austral = LoanComparison.evaluate(AUSTRAL, "Banco", input(DOWN, 72), null);
        assertEquals(new BigDecimal("9.25"), austral.laterRate());
        assertNull(austral.referenceValue());
    }
}
