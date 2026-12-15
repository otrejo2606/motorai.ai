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
import java.time.Instant;
import java.util.UUID;

/**
 * A prequalification request to one bank (add-estudio-crediticio D5). It freezes what the bank sees when it is sent:
 * the vehicle, the simulation and the buyer's budget in the loan currency. Motoria never decides: only the bank moves it
 * to {@link CreditApplicationStatus#PREAPPROVED} or {@link CreditApplicationStatus#DECLINED}.
 */
@Entity
@Table(name = "credit_application", schema = "financing")
public class CreditApplication extends AuditableEntity {

    /** What a request copies when it is sent. Amounts are in the loan currency. */
    public record Snapshot(UUID buyerId, UUID listingId, UUID bankId, UUID productId, String vehicleTitle,
                           Integer vehicleYear, String currency, BigDecimal vehiclePrice, BigDecimal downPayment,
                           int termMonths, BigDecimal annualRate, BigDecimal monthlyPayment,
                           BigDecimal monthlyIncome, BigDecimal monthlyExpenses, BigDecimal monthlyDebtPayments,
                           EmploymentType employmentType, int employmentMonths, BigDecimal debtRatioPct,
                           CapacityResult capacity, int identityRank) {
    }

    /** What a bank offers with a preapproval. Every field is optional. */
    public record Offer(BigDecimal rate, Integer termMonths, BigDecimal amount) {
    }

    @Id
    private UUID id;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "bank_id", nullable = false)
    private UUID bankId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "vehicle_title", nullable = false, length = 200)
    private String vehicleTitle;

    @Column(name = "vehicle_year")
    private Integer vehicleYear;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "vehicle_price", nullable = false, precision = 14, scale = 2)
    private BigDecimal vehiclePrice;

    @Column(name = "down_payment", nullable = false, precision = 14, scale = 2)
    private BigDecimal downPayment;

    @Column(name = "loan_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal loanAmount;

    @Column(name = "term_months", nullable = false)
    private int termMonths;

    @Column(name = "annual_rate", nullable = false, precision = 6, scale = 3)
    private BigDecimal annualRate;

    @Column(name = "monthly_payment", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyPayment;

    @Column(name = "monthly_income", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyIncome;

    @Column(name = "monthly_expenses", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyExpenses;

    @Column(name = "monthly_debt_payments", nullable = false, precision = 14, scale = 2)
    private BigDecimal monthlyDebtPayments;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 20)
    private EmploymentType employmentType;

    @Column(name = "employment_months", nullable = false)
    private int employmentMonths;

    @Column(name = "debt_ratio_pct", nullable = false, precision = 6, scale = 2)
    private BigDecimal debtRatioPct;

    @Enumerated(EnumType.STRING)
    @Column(name = "capacity", nullable = false, length = 10)
    private CapacityResult capacity;

    @Column(name = "identity_rank", nullable = false)
    private int identityRank;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private CreditApplicationStatus status;

    @Column(name = "bank_note", length = 1000)
    private String bankNote;

    @Column(name = "offered_rate", precision = 6, scale = 3)
    private BigDecimal offeredRate;

    @Column(name = "offered_term_months")
    private Integer offeredTermMonths;

    @Column(name = "offered_amount", precision = 14, scale = 2)
    private BigDecimal offeredAmount;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected CreditApplication() {
    }

    public static CreditApplication send(Snapshot s) {
        CreditApplication application = new CreditApplication();
        application.id = UUID.randomUUID();
        application.buyerId = s.buyerId();
        application.listingId = s.listingId();
        application.bankId = s.bankId();
        application.productId = s.productId();
        application.vehicleTitle = s.vehicleTitle();
        application.vehicleYear = s.vehicleYear();
        application.currency = s.currency();
        application.vehiclePrice = s.vehiclePrice();
        application.downPayment = s.downPayment();
        application.loanAmount = s.vehiclePrice().subtract(s.downPayment());
        application.termMonths = s.termMonths();
        application.annualRate = s.annualRate();
        application.monthlyPayment = s.monthlyPayment();
        application.monthlyIncome = s.monthlyIncome();
        application.monthlyExpenses = s.monthlyExpenses();
        application.monthlyDebtPayments = s.monthlyDebtPayments();
        application.employmentType = s.employmentType();
        application.employmentMonths = s.employmentMonths();
        application.debtRatioPct = s.debtRatioPct();
        application.capacity = s.capacity();
        application.identityRank = s.identityRank();
        application.status = CreditApplicationStatus.SENT;
        return application;
    }

    /** The bank opened the request and is studying it. Idempotent. */
    public boolean startReview() {
        if (status == CreditApplicationStatus.SENT) {
            status = CreditApplicationStatus.IN_REVIEW;
            return true;
        }
        if (status == CreditApplicationStatus.IN_REVIEW) {
            return false;
        }
        throw new IllegalStateException("Only a sent request can go into review, not " + status);
    }

    public void preapprove(String note, Offer offer, UUID bankUser, Instant now) {
        requireUndecided();
        status = CreditApplicationStatus.PREAPPROVED;
        bankNote = note;
        offeredRate = offer == null ? null : offer.rate();
        offeredTermMonths = offer == null ? null : offer.termMonths();
        offeredAmount = offer == null ? null : offer.amount();
        decidedAt = now;
        decidedBy = bankUser;
    }

    public void decline(String note, UUID bankUser, Instant now) {
        requireUndecided();
        status = CreditApplicationStatus.DECLINED;
        bankNote = note;
        decidedAt = now;
        decidedBy = bankUser;
    }

    /** The buyer no longer wants the bank to study it. A decided request can still be withdrawn (a preapproval). */
    public void withdraw(Instant now) {
        if (!status.isOpen()) {
            throw new IllegalStateException("The request is already closed: " + status);
        }
        status = CreditApplicationStatus.WITHDRAWN;
        withdrawnAt = now;
    }

    private void requireUndecided() {
        if (status != CreditApplicationStatus.SENT && status != CreditApplicationStatus.IN_REVIEW) {
            throw new IllegalStateException("The request was already decided or withdrawn: " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getBankId() {
        return bankId;
    }

    public UUID getProductId() {
        return productId;
    }

    public String getVehicleTitle() {
        return vehicleTitle;
    }

    public Integer getVehicleYear() {
        return vehicleYear;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getVehiclePrice() {
        return vehiclePrice;
    }

    public BigDecimal getDownPayment() {
        return downPayment;
    }

    public BigDecimal getLoanAmount() {
        return loanAmount;
    }

    public int getTermMonths() {
        return termMonths;
    }

    public BigDecimal getAnnualRate() {
        return annualRate;
    }

    public BigDecimal getMonthlyPayment() {
        return monthlyPayment;
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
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

    public BigDecimal getDebtRatioPct() {
        return debtRatioPct;
    }

    public CapacityResult getCapacity() {
        return capacity;
    }

    public int getIdentityRank() {
        return identityRank;
    }

    public CreditApplicationStatus getStatus() {
        return status;
    }

    public String getBankNote() {
        return bankNote;
    }

    public BigDecimal getOfferedRate() {
        return offeredRate;
    }

    public Integer getOfferedTermMonths() {
        return offeredTermMonths;
    }

    public BigDecimal getOfferedAmount() {
        return offeredAmount;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public Instant getSentAt() {
        return getCreatedAt();
    }
}
