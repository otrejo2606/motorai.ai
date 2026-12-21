package ai.motoria.financing.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A credit line of a bank with its conditions (add-estudio-crediticio D2): minimum down payment, rate, terms and the
 * debt ratio it accepts. {@link #issues} lists the conditions a request does not meet; the bank still decides.
 */
@Entity
@Table(name = "loan_product", schema = "financing")
public class LoanProduct extends AuditableEntity {

    /** Conditions a simulation can break. The portals translate them. */
    public enum Issue {
        DOWN_PAYMENT_TOO_LOW,
        TERM_OUT_OF_RANGE,
        AMOUNT_TOO_LOW,
        AMOUNT_TOO_HIGH,
        VEHICLE_TOO_OLD,
        EMPLOYMENT_TOO_SHORT
    }

    private static final BigDecimal CENT = new BigDecimal("0.01");

    @Id
    private UUID id;

    @Column(name = "bank_id", nullable = false)
    private UUID bankId;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "annual_rate", nullable = false, precision = 6, scale = 3)
    private BigDecimal annualRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "rate_type", nullable = false, length = 10)
    private RateType rateType;

    @Column(name = "min_down_payment_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal minDownPaymentPct;

    @Column(name = "min_term_months", nullable = false)
    private int minTermMonths;

    @Column(name = "max_term_months", nullable = false)
    private int maxTermMonths;

    @Column(name = "max_debt_ratio_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal maxDebtRatioPct;

    @Column(name = "origination_fee_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal originationFeePct;

    @Column(name = "min_amount", precision = 14, scale = 2)
    private BigDecimal minAmount;

    @Column(name = "max_amount", precision = 14, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "max_vehicle_age_years")
    private Integer maxVehicleAgeYears;

    @Column(name = "min_employment_months")
    private Integer minEmploymentMonths;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 10)
    private ProductKind kind = ProductKind.LOAN;

    @Column(name = "notes", length = 500)
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected LoanProduct() {
    }

    public static LoanProduct create(UUID bankId, LoanTerms terms) {
        LoanProduct product = new LoanProduct();
        product.id = UUID.randomUUID();
        product.bankId = bankId;
        product.update(terms);
        return product;
    }

    public void update(LoanTerms terms) {
        this.name = terms.name();
        this.currency = terms.currency();
        this.annualRate = terms.annualRate();
        this.rateType = terms.rateType();
        this.minDownPaymentPct = terms.minDownPaymentPct();
        this.minTermMonths = terms.minTermMonths();
        this.maxTermMonths = terms.maxTermMonths();
        this.maxDebtRatioPct = terms.maxDebtRatioPct();
        this.originationFeePct = terms.originationFeePct() == null ? BigDecimal.ZERO : terms.originationFeePct();
        this.minAmount = terms.minAmount();
        this.maxAmount = terms.maxAmount();
        this.maxVehicleAgeYears = terms.maxVehicleAgeYears();
        this.minEmploymentMonths = terms.minEmploymentMonths();
        this.active = terms.active();
        this.notes = terms.notes();
        this.kind = terms.kind() == null ? ProductKind.LOAN : terms.kind();
    }

    /** The smallest down payment the product accepts for a price, to the cent. */
    public BigDecimal minDownPayment(BigDecimal price) {
        return price.multiply(minDownPaymentPct).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    public BigDecimal originationFee(BigDecimal loanAmount) {
        return loanAmount.multiply(originationFeePct).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /**
     * @param vehicleYear       model year of the car, or null when unknown (then the age rule is not checked)
     * @param currentYear       the calendar year of the request
     * @param employmentMonths  months in the current job or activity, or null when there is no profile yet
     */
    public List<Issue> issues(BigDecimal price, BigDecimal downPayment, int termMonths, Integer vehicleYear,
                              int currentYear, Integer employmentMonths) {
        List<Issue> issues = new ArrayList<>();
        // One cent of slack: a down payment converted from another currency can lose it in the rounding.
        if (downPayment.add(CENT).compareTo(minDownPayment(price)) < 0) {
            issues.add(Issue.DOWN_PAYMENT_TOO_LOW);
        }
        if (termMonths < minTermMonths || termMonths > maxTermMonths) {
            issues.add(Issue.TERM_OUT_OF_RANGE);
        }
        BigDecimal loan = price.subtract(downPayment);
        if (minAmount != null && loan.compareTo(minAmount) < 0) {
            issues.add(Issue.AMOUNT_TOO_LOW);
        }
        if (maxAmount != null && loan.compareTo(maxAmount) > 0) {
            issues.add(Issue.AMOUNT_TOO_HIGH);
        }
        if (maxVehicleAgeYears != null && vehicleYear != null) {
            // Age at the end of the loan, the way banks count it.
            int ageAtEnd = currentYear - vehicleYear + (termMonths + 11) / 12;
            if (ageAtEnd > maxVehicleAgeYears) {
                issues.add(Issue.VEHICLE_TOO_OLD);
            }
        }
        if (minEmploymentMonths != null && employmentMonths != null && employmentMonths < minEmploymentMonths) {
            issues.add(Issue.EMPLOYMENT_TOO_SHORT);
        }
        return issues;
    }

    public UUID getId() {
        return id;
    }

    public UUID getBankId() {
        return bankId;
    }

    public String getName() {
        return name;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getAnnualRate() {
        return annualRate;
    }

    public RateType getRateType() {
        return rateType;
    }

    public BigDecimal getMinDownPaymentPct() {
        return minDownPaymentPct;
    }

    public int getMinTermMonths() {
        return minTermMonths;
    }

    public int getMaxTermMonths() {
        return maxTermMonths;
    }

    public BigDecimal getMaxDebtRatioPct() {
        return maxDebtRatioPct;
    }

    public BigDecimal getOriginationFeePct() {
        return originationFeePct;
    }

    public BigDecimal getMinAmount() {
        return minAmount;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public Integer getMaxVehicleAgeYears() {
        return maxVehicleAgeYears;
    }

    public Integer getMinEmploymentMonths() {
        return minEmploymentMonths;
    }

    public boolean isActive() {
        return active;
    }

    public String getNotes() {
        return notes;
    }

    public ProductKind getKind() {
        return kind;
    }
}
