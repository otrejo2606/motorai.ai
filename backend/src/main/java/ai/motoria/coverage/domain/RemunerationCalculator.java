package ai.motoria.coverage.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Expected remuneration of an attributable event (design D5). Pure: the amounts are configuration of the agreement,
 * never code. With contact and closing rules in the same agreement, a closing rule marked {@code deductAdvance}
 * discounts what was already recognized for the contact (the advance); the result never goes below zero.
 */
public final class RemunerationCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record Rule(RuleEvent event, RuleMode mode, BigDecimal amount, BigDecimal percent, BigDecimal min,
                       BigDecimal max, boolean deductAdvance) {
    }

    private RemunerationCalculator() {
    }

    /** Amount of a contact event (fixed rule); zero when the agreement has no rule for it. */
    public static BigDecimal contact(List<Rule> rules, RuleEvent event) {
        if (!event.isContact()) {
            throw new IllegalArgumentException("Not a contact event: " + event);
        }
        return rules.stream().filter(rule -> rule.event() == event).findFirst()
                .map(rule -> apply(rule, null)).orElse(BigDecimal.ZERO.setScale(2));
    }

    /**
     * Settlement of a closing: the percentage of the base (net premium collected, plan price or disbursement) bounded
     * by the minimum and maximum, less the advance already recognized when the rule says so.
     */
    public static BigDecimal closing(List<Rule> rules, BigDecimal base, BigDecimal advanceRecognized) {
        return rules.stream().filter(rule -> rule.event() == RuleEvent.CLOSING).findFirst().map(rule -> {
            BigDecimal gross = apply(rule, base);
            if (rule.deductAdvance() && advanceRecognized != null) {
                gross = gross.subtract(advanceRecognized).max(BigDecimal.ZERO);
            }
            return gross.setScale(2, RoundingMode.HALF_UP);
        }).orElse(BigDecimal.ZERO.setScale(2));
    }

    public static BigDecimal renewal(List<Rule> rules, BigDecimal base) {
        return rules.stream().filter(rule -> rule.event() == RuleEvent.RENEWAL).findFirst()
                .map(rule -> apply(rule, base)).orElse(BigDecimal.ZERO.setScale(2));
    }

    static BigDecimal apply(Rule rule, BigDecimal base) {
        BigDecimal value;
        if (rule.mode() == RuleMode.FIXED) {
            value = rule.amount() == null ? BigDecimal.ZERO : rule.amount();
        } else {
            if (base == null || base.signum() <= 0) {
                return BigDecimal.ZERO.setScale(2);
            }
            value = base.multiply(rule.percent()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            if (rule.min() != null && value.compareTo(rule.min()) < 0) {
                value = rule.min();
            }
            if (rule.max() != null && value.compareTo(rule.max()) > 0) {
                value = rule.max();
            }
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
