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
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A prequalification request to one bank (add-estudio-crediticio D5). It freezes what the bank sees when it is sent:
 * the vehicle, the simulation and the buyer's budget in the loan currency. Motoria never decides: only the bank moves it
 * to {@link CreditApplicationStatus#PREAPPROVED} or {@link CreditApplicationStatus#DECLINED}, and reports the end
 * ({@link CreditApplicationStatus#FORMALIZED} or {@link CreditApplicationStatus#CANCELLED}).
 * <p>
 * Apart from the credit decision, a request is a lead for the bank (D9, D11): it is qualified or not, with the reasons,
 * when it is sent; the bank accepts a qualified lead or rejects it as not qualified, or documents a prior contact within
 * the days of its agreement. That is what the remuneration of the agreement depends on (D12).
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

    @Column(name = "mot_code", length = 9)
    private String motCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "product_kind", nullable = false, length = 10)
    private ProductKind productKind = ProductKind.LOAN;

    @Column(name = "qualified", nullable = false)
    private boolean qualified;

    @Column(name = "qualification_reasons", length = 300)
    private String qualificationReasons;

    @Column(name = "qualified_at")
    private Instant qualifiedAt;

    @Column(name = "attribution_until")
    private Instant attributionUntil;

    @Enumerated(EnumType.STRING)
    @Column(name = "lead_status", nullable = false, length = 15)
    private LeadStatus leadStatus = LeadStatus.NOT_QUALIFIED;

    @Column(name = "lead_note", length = 1000)
    private String leadNote;

    @Column(name = "lead_decided_at")
    private Instant leadDecidedAt;

    @Column(name = "lead_decided_by")
    private UUID leadDecidedBy;

    @Column(name = "prior_contact_note", length = 1000)
    private String priorContactNote;

    @Column(name = "prior_contact_evidence", length = 500)
    private String priorContactEvidence;

    @Column(name = "prior_contact_at")
    private Instant priorContactAt;

    @Column(name = "disbursed_amount", precision = 14, scale = 2)
    private BigDecimal disbursedAmount;

    @Column(name = "formalized_on")
    private LocalDate formalizedOn;

    @Column(name = "formalized_at")
    private Instant formalizedAt;

    @Column(name = "includes_insurance", nullable = false)
    private boolean includesInsurance;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_note", length = 1000)
    private String cancelNote;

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

    // ---------- lead (D9, D11) ----------

    /**
     * Records whether the request is a qualified lead, when it is sent.
     *
     * @param attributionWindow days of the agreement of the bank (or the default) from the moment it was sent
     */
    public void qualify(String code, ProductKind kind, List<QualificationReason> reasons, Duration attributionWindow,
                        Instant now) {
        this.motCode = code;
        this.productKind = kind == null ? ProductKind.LOAN : kind;
        this.qualified = reasons == null || reasons.isEmpty();
        this.qualificationReasons = Qualification.join(reasons);
        this.qualifiedAt = now;
        Instant sent = getCreatedAt() == null ? now : getCreatedAt();
        this.attributionUntil = sent.plus(attributionWindow);
        this.leadStatus = qualified ? LeadStatus.PENDING : LeadStatus.NOT_QUALIFIED;
    }

    /** The bank accepts the qualified request as a lead. */
    public void acceptLead(UUID bankUser, Instant now) {
        if (status == CreditApplicationStatus.WITHDRAWN) {
            throw new IllegalStateException("The buyer withdrew the request");
        }
        if (leadStatus != LeadStatus.PENDING) {
            throw new IllegalStateException("Only a qualified request pending acceptance can be accepted, not "
                    + leadStatus);
        }
        leadStatus = LeadStatus.ACCEPTED;
        leadDecidedAt = now;
        leadDecidedBy = bankUser;
    }

    /** The bank rejects the request as not qualified; the reason is required. */
    public void rejectLead(String note, UUID bankUser, Instant now) {
        if (note == null || note.isBlank()) {
            throw new IllegalArgumentException("The reason is required");
        }
        if (leadStatus != LeadStatus.PENDING) {
            throw new IllegalStateException("Only a qualified request pending acceptance can be rejected, not "
                    + leadStatus);
        }
        leadStatus = LeadStatus.REJECTED;
        leadNote = note.strip();
        leadDecidedAt = now;
        leadDecidedBy = bankUser;
    }

    /**
     * The bank documents that it already had this buyer in contact for this car: with a note and evidence, within the
     * days of its agreement since the request was sent, and before accepting it. The request stops being qualified.
     */
    public void markPriorContact(String note, String evidence, int days, UUID bankUser, Instant now) {
        if (note == null || note.isBlank() || evidence == null || evidence.isBlank()) {
            throw new IllegalArgumentException("A prior contact needs a note and evidence");
        }
        if (leadStatus != LeadStatus.PENDING) {
            throw new IllegalStateException("A prior contact is reported before accepting the request, not "
                    + leadStatus);
        }
        if (now.isAfter(priorContactDeadline(days))) {
            throw new IllegalStateException("The days to report a prior contact are over");
        }
        List<QualificationReason> reasons = new ArrayList<>(qualificationReasons());
        reasons.add(QualificationReason.PRIOR_CONTACT);
        qualified = false;
        qualificationReasons = Qualification.join(reasons);
        leadStatus = LeadStatus.NOT_QUALIFIED;
        priorContactNote = note.strip();
        priorContactEvidence = evidence.strip();
        priorContactAt = now;
        leadDecidedAt = now;
        leadDecidedBy = bankUser;
    }

    public Instant priorContactDeadline(int days) {
        Instant sent = getCreatedAt() == null ? qualifiedAt : getCreatedAt();
        return sent == null ? null : sent.plus(Duration.ofDays(days));
    }

    /**
     * The bank formalized the loan. A qualified lead still pending is accepted with it (formalizing it is accepting
     * it); returns true in that case.
     */
    public boolean formalize(BigDecimal amount, LocalDate on, boolean insuranceIncluded, UUID bankUser, Instant now) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("The amount disbursed must be positive");
        }
        if (on == null) {
            throw new IllegalArgumentException("The date of the formalization is required");
        }
        if (status != CreditApplicationStatus.SENT && status != CreditApplicationStatus.IN_REVIEW
                && status != CreditApplicationStatus.PREAPPROVED) {
            throw new IllegalStateException("Only an open request can be formalized, not " + status);
        }
        status = CreditApplicationStatus.FORMALIZED;
        disbursedAmount = amount;
        formalizedOn = on;
        formalizedAt = now;
        includesInsurance = insuranceIncluded;
        if (decidedAt == null) {
            decidedAt = now;
            decidedBy = bankUser;
        }
        if (leadStatus == LeadStatus.PENDING) {
            leadStatus = LeadStatus.ACCEPTED;
            leadDecidedAt = now;
            leadDecidedBy = bankUser;
            return true;
        }
        return false;
    }

    /** The bank reports that the loan will not be formalized. */
    public void cancel(String note, Instant now) {
        if (status != CreditApplicationStatus.SENT && status != CreditApplicationStatus.IN_REVIEW
                && status != CreditApplicationStatus.PREAPPROVED) {
            throw new IllegalStateException("Only an open request can be cancelled, not " + status);
        }
        status = CreditApplicationStatus.CANCELLED;
        cancelledAt = now;
        cancelNote = note == null || note.isBlank() ? null : note.strip();
    }

    /** Whether the moment is inside the attribution window of the request. */
    public boolean withinWindow(Instant at) {
        return attributionUntil != null && at != null && !at.isAfter(attributionUntil);
    }

    public List<QualificationReason> qualificationReasons() {
        return Qualification.split(qualificationReasons);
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

    public String getMotCode() {
        return motCode;
    }

    public ProductKind getProductKind() {
        return productKind;
    }

    public boolean isQualified() {
        return qualified;
    }

    public Instant getQualifiedAt() {
        return qualifiedAt;
    }

    public Instant getAttributionUntil() {
        return attributionUntil;
    }

    public LeadStatus getLeadStatus() {
        return leadStatus;
    }

    public String getLeadNote() {
        return leadNote;
    }

    public Instant getLeadDecidedAt() {
        return leadDecidedAt;
    }

    public String getPriorContactNote() {
        return priorContactNote;
    }

    public String getPriorContactEvidence() {
        return priorContactEvidence;
    }

    public Instant getPriorContactAt() {
        return priorContactAt;
    }

    public BigDecimal getDisbursedAmount() {
        return disbursedAmount;
    }

    public LocalDate getFormalizedOn() {
        return formalizedOn;
    }

    public Instant getFormalizedAt() {
        return formalizedAt;
    }

    public boolean isIncludesInsurance() {
        return includesInsurance;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelNote() {
        return cancelNote;
    }
}
