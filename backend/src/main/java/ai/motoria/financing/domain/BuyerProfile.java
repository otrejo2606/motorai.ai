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
import java.util.UUID;

/**
 * The minimum a bank needs to judge debt capacity (add-estudio-crediticio D3): income, living expenses, current debt
 * payments and how the person earns a living. Declared by the buyer; no protected variables (sex, age, marital
 * status, nationality, and so on). Only its owner sees it; a bank sees the copy inside a request it received.
 */
@Entity
@Table(name = "buyer_profile", schema = "financing")
public class BuyerProfile extends AuditableEntity {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "net_monthly_income", nullable = false, precision = 14, scale = 2)
    private BigDecimal netMonthlyIncome;

    @Column(name = "other_monthly_income", nullable = false, precision = 14, scale = 2)
    private BigDecimal otherMonthlyIncome;

    @Column(name = "monthly_expenses", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyExpenses;

    @Column(name = "monthly_debt_payments", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyDebtPayments;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 20)
    private EmploymentType employmentType;

    @Column(name = "employment_months", nullable = false)
    private int employmentMonths;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected BuyerProfile() {
    }

    public static BuyerProfile create(UUID userId) {
        BuyerProfile profile = new BuyerProfile();
        profile.userId = userId;
        return profile;
    }

    public void update(String currency, BigDecimal netMonthlyIncome, BigDecimal otherMonthlyIncome,
                       BigDecimal monthlyExpenses, BigDecimal monthlyDebtPayments, EmploymentType employmentType,
                       int employmentMonths) {
        this.currency = currency;
        this.netMonthlyIncome = netMonthlyIncome;
        this.otherMonthlyIncome = otherMonthlyIncome == null ? BigDecimal.ZERO : otherMonthlyIncome;
        this.monthlyExpenses = monthlyExpenses;
        this.monthlyDebtPayments = monthlyDebtPayments == null ? BigDecimal.ZERO : monthlyDebtPayments;
        this.employmentType = employmentType;
        this.employmentMonths = employmentMonths;
    }

    public BigDecimal totalIncome() {
        return netMonthlyIncome.add(otherMonthlyIncome);
    }

    public UUID getUserId() {
        return userId;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getNetMonthlyIncome() {
        return netMonthlyIncome;
    }

    public BigDecimal getOtherMonthlyIncome() {
        return otherMonthlyIncome;
    }

    public BigDecimal getMonthlyExpenses() {
        return monthlyExpenses;
    }

    public BigDecimal getMonthlyDebtPayments() {
        return monthlyDebtPayments;
    }

    public EmploymentType getEmploymentType() {
        return employmentType;
    }

    public int getEmploymentMonths() {
        return employmentMonths;
    }
}
