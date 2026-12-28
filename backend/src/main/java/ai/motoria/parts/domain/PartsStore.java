package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * A partner store of the marketplace (add-marketplace-accesorios): tire stores, parts, accessories or audio shops. It
 * asks to join from the portal and the backoffice approves it; only ACTIVE stores show products and receive orders.
 * Commission: per category of this store, else {@code commissionPct} of the whole store, else the category's default.
 * {@code payInStore} lets buyers choose to pay at the store (off by default).
 */
@Entity
@Table(name = "store", schema = "parts")
public class PartsStore extends AuditableEntity {

    public static final BigDecimal MAX_COMMISSION = new BigDecimal("50");

    @Id
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "legal_name", nullable = false, length = 200)
    private String legalName;

    @Column(name = "legal_id", nullable = false, length = 40)
    private String legalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 12)
    private StoreKind kind;

    @Column(name = "bank_account", length = 34)
    private String bankAccount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "category_commissions", nullable = false, columnDefinition = "jsonb")
    private Map<String, BigDecimal> categoryCommissions = new LinkedHashMap<>();

    @Column(name = "pay_in_store", nullable = false)
    private boolean payInStore;

    @Column(name = "province", nullable = false, length = 40)
    private String province;

    @Column(name = "canton", nullable = false, length = 60)
    private String canton;

    @Column(name = "address", nullable = false, length = 300)
    private String address;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", nullable = false, length = 200)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private StoreStatus status;

    @Column(name = "commission_pct", precision = 5, scale = 2)
    private BigDecimal commissionPct;

    @Column(name = "applicant_id", nullable = false, updatable = false)
    private UUID applicantId;

    @Column(name = "approved_by", length = 255)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartsStore() {
    }

    public static PartsStore apply(UUID applicantId, Profile profile) {
        PartsStore store = new PartsStore();
        store.id = UUID.randomUUID();
        store.applicantId = Objects.requireNonNull(applicantId);
        store.status = StoreStatus.PENDING;
        store.update(profile);
        return store;
    }

    /** Commercial and contact data of the store. */
    public record Profile(String name, String legalName, String legalId, StoreKind kind, String province,
                          String canton, String address, String phone, String email, String bankAccount) {
    }

    public void update(Profile profile) {
        this.name = profile.name().strip();
        this.legalName = profile.legalName().strip();
        this.legalId = profile.legalId().strip();
        this.province = profile.province().strip();
        this.canton = profile.canton().strip();
        this.address = profile.address().strip();
        this.phone = profile.phone().strip();
        this.email = profile.email().strip();
        this.kind = profile.kind() == null ? StoreKind.MIXED : profile.kind();
        String account = profile.bankAccount() == null ? null
                : profile.bankAccount().replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (account != null && !account.isEmpty() && !account.matches("[A-Z]{2}[0-9]{2}[A-Z0-9]{10,30}")) {
            throw new IllegalArgumentException("bankAccount");
        }
        this.bankAccount = account == null || account.isEmpty() ? null : account;
    }

    /** The store accepts (or not) that buyers pay at the store. */
    public void allowPayInStore(boolean allowed) {
        this.payInStore = allowed;
    }

    /** Percentage of this store for a category; null removes it. */
    public void changeCategoryCommission(String category, BigDecimal pct) {
        if (category == null || !PartCategory.CODE.matcher(category).matches()) {
            throw new IllegalArgumentException("category");
        }
        if (pct == null) {
            categoryCommissions.remove(category);
            return;
        }
        if (pct.signum() < 0 || pct.compareTo(MAX_COMMISSION) > 0) {
            throw new IllegalArgumentException("The commission must be between 0 and 50 %");
        }
        Map<String, BigDecimal> copy = new LinkedHashMap<>(categoryCommissions);
        copy.put(category, pct.setScale(2, RoundingMode.HALF_UP));
        categoryCommissions = copy;
    }

    /**
     * Percentage for a product of a category: this store's for the category, else the store's, else the category's
     * default (with its parent's), else the global default.
     */
    public BigDecimal commissionFor(String category, BigDecimal categoryDefault, BigDecimal globalDefault) {
        BigDecimal own = categoryCommissions.get(category);
        if (own != null) {
            return own;
        }
        if (commissionPct != null) {
            return commissionPct;
        }
        return categoryDefault != null ? categoryDefault : globalDefault;
    }

    public void approve(BigDecimal commissionPct, String by, Instant at) {
        if (status == StoreStatus.ACTIVE) {
            throw new IllegalStateException("The store is already active");
        }
        changeCommission(commissionPct);
        this.status = StoreStatus.ACTIVE;
        this.approvedBy = Objects.requireNonNull(by);
        this.approvedAt = Objects.requireNonNull(at);
        this.suspensionReason = null;
    }

    public void suspend(String reason) {
        if (status != StoreStatus.ACTIVE) {
            throw new IllegalStateException("Only an active store is suspended");
        }
        this.status = StoreStatus.SUSPENDED;
        this.suspensionReason = Objects.requireNonNull(reason).strip();
    }

    public void reactivate() {
        if (status != StoreStatus.SUSPENDED) {
            throw new IllegalStateException("Only a suspended store is reactivated");
        }
        this.status = StoreStatus.ACTIVE;
        this.suspensionReason = null;
    }

    /** Null goes back to the default percentage. */
    public void changeCommission(BigDecimal pct) {
        if (pct != null && (pct.signum() < 0 || pct.compareTo(MAX_COMMISSION) > 0)) {
            throw new IllegalArgumentException("The commission must be between 0 and 50 %");
        }
        this.commissionPct = pct;
    }

    public StoreKind getKind() {
        return kind;
    }

    public String getBankAccount() {
        return bankAccount;
    }

    public Map<String, BigDecimal> getCategoryCommissions() {
        return Map.copyOf(categoryCommissions);
    }

    public boolean isPayInStore() {
        return payInStore;
    }

    public boolean isActive() {
        return status == StoreStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getLegalId() {
        return legalId;
    }

    public String getProvince() {
        return province;
    }

    public String getCanton() {
        return canton;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public StoreStatus getStatus() {
        return status;
    }

    public BigDecimal getCommissionPct() {
        return commissionPct;
    }

    public UUID getApplicantId() {
        return applicantId;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public String getSuspensionReason() {
        return suspensionReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
