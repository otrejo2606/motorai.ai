package ai.motoria.financing.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

/**
 * Compares the products banks publish in Motoria on the same car, down payment and term (add-comparador-credito D2).
 * For each product: whether it qualifies and why not, with the correction that would make it qualify; the installment
 * at the initial rate; and the total cost. No bank pays for its position: the order is only the chosen criterion, with
 * the bank and product names as a neutral tie-breaker. Pure; the service converts amounts to the product currency.
 */
public final class LoanComparison {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private LoanComparison() {
    }

    /** Why a product does not qualify. The portals translate them. */
    public enum Reason {
        DOWN_PAYMENT_TOO_LOW,
        TERM_OUT_OF_RANGE,
        AMOUNT_TOO_LOW,
        AMOUNT_TOO_HIGH,
        VEHICLE_TOO_OLD,
        CURRENCY_MISMATCH
    }

    public enum Sort {
        TOTAL_COST,
        MONTHLY_PAYMENT,
        RATE,
        MIN_DOWN_PAYMENT
    }

    /**
     * The buyer's scenario, in the PRODUCT currency.
     *
     * @param currency         the currency the buyer asked for
     * @param vehicleYear      null when unknown (the age rule is then not checked)
     * @param transferEstimate estimated transfer cost, added to the total cost when the bank does not include it
     */
    public record Input(String currency, BigDecimal price, BigDecimal downPayment, int termMonths, Integer vehicleYear,
                        int currentYear, BigDecimal transferEstimate) {
    }

    /** Values that make the product qualify; the percentage is the same in any currency. */
    public record Suggestion(BigDecimal downPaymentPct, BigDecimal downPayment, int termMonths, String currency,
                             BigDecimal monthlyPayment) {
    }

    /**
     * @param laterRate      estimated rate after the fixed period (reference value plus margin), or null
     * @param transferAdded  the transfer estimate added to the total (zero when the bank includes it)
     * @param purchaseOption the leasing's residual paid at the end to keep the car (zero for a loan)
     * @param totalCost      installments + origination fee + transfer added + purchase option
     * @param suggestion     null when the product qualifies or no change of down payment, term or currency fixes it
     */
    public record Evaluation(LoanProduct product, String bankName, boolean qualifies, List<Reason> reasons,
                             BigDecimal price, BigDecimal downPayment, BigDecimal loanAmount, int termMonths,
                             BigDecimal originationFee, BigDecimal transferAdded, BigDecimal purchaseOption,
                             BigDecimal referenceValue, BigDecimal laterRate, LoanCostEstimate.Result cost,
                             BigDecimal totalCost, Suggestion suggestion) {

        public BigDecimal monthlyPayment() {
            return cost.initialPayment();
        }
    }

    /**
     * @param referenceValue current value of the product's reference rate, or null when none is configured
     */
    public static Evaluation evaluate(LoanProduct product, String bankName, Input input, BigDecimal referenceValue) {
        List<Reason> reasons = reasons(product, input, input.downPayment(), input.termMonths(), input.currency());
        Suggestion suggestion = reasons.isEmpty() ? null : suggestion(product, input, referenceValue, reasons);
        return evaluation(product, bankName, input, input.downPayment(), input.termMonths(), referenceValue, reasons,
                suggestion);
    }

    /** Qualifying products first, each group by the criterion; then bank and product name. */
    public static List<Evaluation> rank(List<Evaluation> evaluations, Sort sort,
                                        Function<Evaluation, BigDecimal> totalCostInRequestedCurrency,
                                        Function<Evaluation, BigDecimal> paymentInRequestedCurrency) {
        Comparator<Evaluation> criterion = switch (sort == null ? Sort.TOTAL_COST : sort) {
            case TOTAL_COST -> Comparator.comparing(totalCostInRequestedCurrency);
            case MONTHLY_PAYMENT -> Comparator.comparing(paymentInRequestedCurrency);
            case RATE -> Comparator.comparing(e -> e.product().getAnnualRate());
            case MIN_DOWN_PAYMENT -> Comparator.comparing(e -> e.product().getMinDownPaymentPct());
        };
        Comparator<Evaluation> order = Comparator.comparing((Evaluation e) -> !e.qualifies())
                .thenComparing(criterion)
                .thenComparing(e -> e.bankName() == null ? "" : e.bankName())
                .thenComparing(e -> e.product().getName());
        List<Evaluation> sorted = new ArrayList<>(evaluations);
        sorted.sort(order);
        return sorted;
    }

    /** Most expensive minus cheapest total cost among the qualifying products; zero with fewer than two. */
    public static BigDecimal savings(List<Evaluation> evaluations) {
        List<BigDecimal> costs = evaluations.stream().filter(Evaluation::qualifies).map(Evaluation::totalCost)
                .toList();
        if (costs.size() < 2) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal max = costs.stream().max(BigDecimal::compareTo).orElseThrow();
        BigDecimal min = costs.stream().min(BigDecimal::compareTo).orElseThrow();
        return max.subtract(min);
    }

    // ---------- internals ----------

    static List<Reason> reasons(LoanProduct product, Input input, BigDecimal downPayment, int termMonths,
                                String currency) {
        List<Reason> reasons = new ArrayList<>();
        for (LoanProduct.Issue issue : product.issues(input.price(), downPayment, termMonths, input.vehicleYear(),
                input.currentYear(), null)) {
            if (issue != LoanProduct.Issue.EMPLOYMENT_TOO_SHORT) {
                reasons.add(Reason.valueOf(issue.name()));
            }
        }
        if (!product.getCurrency().equals(currency)) {
            reasons.add(Reason.CURRENCY_MISMATCH);
        }
        return reasons;
    }

    private static Suggestion suggestion(LoanProduct product, Input input, BigDecimal referenceValue,
                                         List<Reason> reasons) {
        BigDecimal price = input.price();
        BigDecimal down = input.downPayment();
        int term = input.termMonths();
        String currency = input.currency();
        boolean roundDown = false;
        for (Reason reason : reasons) {
            switch (reason) {
                case DOWN_PAYMENT_TOO_LOW -> down = down.max(product.minDownPayment(price));
                case AMOUNT_TOO_HIGH -> down = down.max(price.subtract(product.getMaxAmount()));
                case AMOUNT_TOO_LOW -> {
                    down = down.min(price.subtract(product.getMinAmount()));
                    roundDown = true;
                }
                case TERM_OUT_OF_RANGE -> term = Math.max(product.getMinTermMonths(),
                        Math.min(term, product.getMaxTermMonths()));
                case VEHICLE_TOO_OLD -> {
                    int age = input.currentYear() - input.vehicleYear();
                    int maxTerm = (product.getMaxVehicleAgeYears() - age) * 12;
                    if (maxTerm >= product.getMinTermMonths()) {
                        term = Math.min(term, maxTerm);
                    }
                }
                case CURRENCY_MISMATCH -> currency = product.getCurrency();
            }
        }
        if (down.signum() < 0 || down.compareTo(price) >= 0) {
            return null;
        }
        // A whole percentage the buyer can pick in the form, rounded towards meeting the condition.
        BigDecimal pct = down.multiply(HUNDRED).divide(price, 0, roundDown ? RoundingMode.FLOOR : RoundingMode.CEILING);
        BigDecimal roundedDown = price.multiply(pct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        if (!reasons(product, input, roundedDown, term, currency).isEmpty()) {
            return null;
        }
        Evaluation retry = evaluation(product, null, input, roundedDown, term, referenceValue, List.of(), null);
        return new Suggestion(pct, roundedDown, term, currency, retry.monthlyPayment());
    }

    private static Evaluation evaluation(LoanProduct product, String bankName, Input input, BigDecimal downPayment,
                                         int termMonths, BigDecimal referenceValue, List<Reason> reasons,
                                         Suggestion suggestion) {
        BigDecimal price = input.price().setScale(2, RoundingMode.HALF_UP);
        BigDecimal down = downPayment.max(BigDecimal.ZERO).min(price).setScale(2, RoundingMode.HALF_UP);
        BigDecimal loan = price.subtract(down);
        int term = Math.max(1, Math.min(termMonths, 120));
        BigDecimal purchaseOption = product.getKind() == ProductKind.LEASING && product.getPurchaseOptionPct() != null
                ? price.multiply(product.getPurchaseOptionPct()).divide(HUNDRED, 2, RoundingMode.HALF_UP).min(loan)
                : BigDecimal.ZERO.setScale(2);
        Integer fixedMonths = product.fixedMonthsWithin(term);
        BigDecimal laterRate = null;
        if (fixedMonths != null) {
            // Without a configured reference value the estimate keeps the initial rate (and says so).
            laterRate = referenceValue == null ? product.getAnnualRate()
                    : referenceValue.add(product.getReferenceMargin());
        }
        LoanCostEstimate.Result cost = LoanCostEstimate.estimate(loan, term, product.getAnnualRate(), fixedMonths,
                laterRate, purchaseOption, product.getRateType() == RateType.VARIABLE);
        BigDecimal fee = product.originationFee(loan);
        BigDecimal transfer = product.isTransferIncluded() || input.transferEstimate() == null
                ? BigDecimal.ZERO.setScale(2) : input.transferEstimate().setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = cost.installmentsTotal().add(fee).add(transfer).add(cost.residual());
        return new Evaluation(product, bankName, reasons.isEmpty(), List.copyOf(reasons), price, down, loan, term, fee,
                transfer, cost.residual(), referenceValue, laterRate, cost, total, suggestion);
    }
}
