package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Agreement with a partner for one product (design D5): validity, attribution window and remuneration rules. Nothing
 * is payable without the signature; an insurance agreement also needs the compliance approval (owner gate 0.2).
 */
@Entity
@Table(name = "agreement", schema = "coverage")
public class Agreement extends AuditableEntity {

    public static final int DEFAULT_ATTRIBUTION_DAYS = 30;
    public static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "product", nullable = false, length = 20, updatable = false)
    private CoverageProduct product;

    @Column(name = "reference", length = 60)
    private String reference;

    @Column(name = "signed_at")
    private Instant signedAt;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Column(name = "attribution_days", nullable = false)
    private int attributionDays;

    @Column(name = "compliance_approved_at")
    private Instant complianceApprovedAt;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "active", nullable = false)
    private boolean active;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "agreement_id", nullable = false, updatable = false)
    private List<RemunerationRule> rules = new ArrayList<>();

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Agreement() {
    }

    public static Agreement create(UUID partnerId, CoverageProduct product, LocalDate validFrom, String currency) {
        Agreement agreement = new Agreement();
        agreement.id = UUID.randomUUID();
        agreement.partnerId = Objects.requireNonNull(partnerId);
        agreement.product = Objects.requireNonNull(product);
        agreement.attributionDays = DEFAULT_ATTRIBUTION_DAYS;
        agreement.currency = currency == null ? "USD" : currency;
        agreement.active = true;
        agreement.validity(validFrom, null);
        return agreement;
    }

    public void validity(LocalDate from, LocalDate until) {
        this.validFrom = Objects.requireNonNull(from);
        if (until != null && until.isBefore(from)) {
            throw new IllegalArgumentException("The agreement ends before it starts");
        }
        this.validUntil = until;
    }

    public void attributionDays(int days) {
        if (days < 1 || days > 365) {
            throw new IllegalArgumentException("The attribution window must be between 1 and 365 days");
        }
        this.attributionDays = days;
    }

    public void details(String reference, String notes) {
        this.reference = reference == null || reference.isBlank() ? null : reference.strip();
        this.notes = notes == null || notes.isBlank() ? null : notes.strip();
    }

    public void sign(Instant at) {
        this.signedAt = Objects.requireNonNull(at);
    }

    public void approveCompliance(Instant at) {
        this.complianceApprovedAt = at;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void replaceRules(List<RemunerationRule> next) {
        rules.clear();
        rules.addAll(next);
    }

    /** Valid on this day (Costa Rica calendar), active and signed. */
    public boolean inForceAt(Instant at) {
        if (!active || signedAt == null || at == null) {
            return false;
        }
        LocalDate day = at.atZone(ZONE).toLocalDate();
        return !day.isBefore(validFrom) && (validUntil == null || !day.isAfter(validUntil));
    }

    /**
     * Whether remuneration can be recognized at this moment: in force and, for insurance, with the compliance approval
     * recorded (design D5, owner gate 0.2).
     */
    public boolean payableAt(Instant at) {
        return inForceAt(at) && (product != CoverageProduct.INSURANCE || complianceApprovedAt != null);
    }

    public Optional<RemunerationRule> rule(RuleEvent event) {
        return rules.stream().filter(rule -> rule.getEvent() == event).findFirst();
    }

    public UUID getId() {
        return id;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public CoverageProduct getProduct() {
        return product;
    }

    public String getReference() {
        return reference;
    }

    public Instant getSignedAt() {
        return signedAt;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public LocalDate getValidUntil() {
        return validUntil;
    }

    public int getAttributionDays() {
        return attributionDays;
    }

    public Instant getComplianceApprovedAt() {
        return complianceApprovedAt;
    }

    public String getCurrency() {
        return currency;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isActive() {
        return active;
    }

    public List<RemunerationRule> getRules() {
        return List.copyOf(rules);
    }
}
