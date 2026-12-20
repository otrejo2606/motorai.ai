package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

/** One remunerable event of an agreement: a fixed amount or a percentage with minimum and maximum (design D5). */
@Entity
@Table(name = "remuneration_rule", schema = "coverage")
public class RemunerationRule extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event", nullable = false, length = 30)
    private RuleEvent event;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 10)
    private RuleMode mode;

    @Column(name = "amount", precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "percent", precision = 7, scale = 4)
    private BigDecimal percent;

    @Column(name = "min_amount", precision = 12, scale = 2)
    private BigDecimal minAmount;

    @Column(name = "max_amount", precision = 12, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "deduct_advance", nullable = false)
    private boolean deductAdvance;

    protected RemunerationRule() {
    }

    public static RemunerationRule fixed(RuleEvent event, BigDecimal amount) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("A fixed rule needs an amount");
        }
        RemunerationRule rule = base(event, RuleMode.FIXED);
        rule.amount = amount;
        return rule;
    }

    public static RemunerationRule percent(RuleEvent event, BigDecimal percent, BigDecimal min, BigDecimal max,
                                           boolean deductAdvance) {
        if (percent == null || percent.signum() < 0 || percent.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("A percentage rule needs a percentage between 0 and 100");
        }
        if (min != null && max != null && max.compareTo(min) < 0) {
            throw new IllegalArgumentException("The maximum is below the minimum");
        }
        RemunerationRule rule = base(event, RuleMode.PERCENT);
        rule.percent = percent;
        rule.minAmount = min;
        rule.maxAmount = max;
        rule.deductAdvance = deductAdvance;
        return rule;
    }

    private static RemunerationRule base(RuleEvent event, RuleMode mode) {
        RemunerationRule rule = new RemunerationRule();
        rule.id = UUID.randomUUID();
        rule.event = Objects.requireNonNull(event);
        rule.mode = mode;
        return rule;
    }

    public RemunerationCalculator.Rule toRule() {
        return new RemunerationCalculator.Rule(event, mode, amount, percent, minAmount, maxAmount, deductAdvance);
    }

    public UUID getId() {
        return id;
    }

    public RuleEvent getEvent() {
        return event;
    }

    public RuleMode getMode() {
        return mode;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public BigDecimal getPercent() {
        return percent;
    }

    public BigDecimal getMinAmount() {
        return minAmount;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public boolean isDeductAdvance() {
        return deductAdvance;
    }
}
