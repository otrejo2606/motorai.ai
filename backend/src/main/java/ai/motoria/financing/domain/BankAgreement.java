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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.UUID;

/**
 * Remuneration agreement of a bank (add-estudio-crediticio D12): one per bank, with one mode active. Amounts in USD.
 * The values are what each bank signs: the code only checks the floor of the fee per request and the ranges. Nothing is
 * accrued while the agreement is inactive, unsigned or out of its dates.
 */
@Entity
@Table(name = "bank_agreement", schema = "financing")
public class BankAgreement extends AuditableEntity {

    public static final ZoneId ZONE = ZoneId.of("America/Costa_Rica");
    public static final BigDecimal MIN_LEASING_PCT = new BigDecimal("0.75");
    public static final BigDecimal MAX_LEASING_PCT = BigDecimal.ONE;
    private static final BigDecimal MAX_DISBURSEMENT_PCT = BigDecimal.valueOf(5);

    /** What the backoffice signs with the bank. */
    public record Terms(RemunerationMode mode, BigDecimal requestFee, BigDecimal disbursementPct,
                        BigDecimal leasingPct, BigDecimal minFee, BigDecimal maxFee, int attributionDays,
                        int priorContactDays, LocalDate validFrom, LocalDate validUntil, Instant signedAt,
                        boolean active, String reference, String notes) {
    }

    @Id
    private UUID id;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private UUID bankId;

    @Column(name = "reference", length = 60)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private RemunerationMode mode;

    @Column(name = "request_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal requestFee;

    @Column(name = "disbursement_pct", nullable = false, precision = 6, scale = 4)
    private BigDecimal disbursementPct;

    @Column(name = "leasing_pct", nullable = false, precision = 6, scale = 4)
    private BigDecimal leasingPct;

    @Column(name = "min_fee", precision = 10, scale = 2)
    private BigDecimal minFee;

    @Column(name = "max_fee", precision = 10, scale = 2)
    private BigDecimal maxFee;

    @Column(name = "attribution_days", nullable = false)
    private int attributionDays;

    @Column(name = "prior_contact_days", nullable = false)
    private int priorContactDays;

    @Column(name = "signed_at")
    private Instant signedAt;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_until")
    private LocalDate validUntil;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected BankAgreement() {
    }

    public static BankAgreement create(UUID bankId, Terms terms, BigDecimal requestFeeFloor) {
        BankAgreement agreement = new BankAgreement();
        agreement.id = UUID.randomUUID();
        agreement.bankId = Objects.requireNonNull(bankId);
        agreement.update(terms, requestFeeFloor);
        return agreement;
    }

    /**
     * @throws IllegalArgumentException when a value is out of range: the fee per request below the floor, a leasing
     *                                  percentage outside 0.75–1 %, a maximum below the minimum, or reversed dates
     */
    public void update(Terms terms, BigDecimal requestFeeFloor) {
        validate(terms, requestFeeFloor);
        this.mode = terms.mode();
        this.requestFee = terms.requestFee();
        this.disbursementPct = terms.disbursementPct();
        this.leasingPct = terms.leasingPct();
        this.minFee = terms.minFee();
        this.maxFee = terms.maxFee();
        this.attributionDays = terms.attributionDays();
        this.priorContactDays = terms.priorContactDays();
        this.validFrom = terms.validFrom();
        this.validUntil = terms.validUntil();
        this.signedAt = terms.signedAt();
        this.active = terms.active();
        this.reference = blankToNull(terms.reference());
        this.notes = blankToNull(terms.notes());
    }

    static void validate(Terms terms, BigDecimal requestFeeFloor) {
        if (terms.mode() == null) {
            throw new IllegalArgumentException("The agreement needs one remuneration mode");
        }
        if (terms.requestFee() == null || terms.requestFee().signum() <= 0
                || (requestFeeFloor != null && terms.requestFee().compareTo(requestFeeFloor) < 0)) {
            throw new IllegalArgumentException("The fee per request must not be below the floor of USD "
                    + requestFeeFloor);
        }
        if (terms.disbursementPct() == null || terms.disbursementPct().signum() <= 0
                || terms.disbursementPct().compareTo(MAX_DISBURSEMENT_PCT) > 0) {
            throw new IllegalArgumentException("The disbursement percentage must be above 0 and at most 5");
        }
        if (terms.leasingPct() == null || terms.leasingPct().compareTo(MIN_LEASING_PCT) < 0
                || terms.leasingPct().compareTo(MAX_LEASING_PCT) > 0) {
            throw new IllegalArgumentException("The leasing percentage must be between 0.75 and 1");
        }
        if ((terms.minFee() != null && terms.minFee().signum() < 0)
                || (terms.minFee() != null && terms.maxFee() != null && terms.maxFee().compareTo(terms.minFee()) < 0)) {
            throw new IllegalArgumentException("The maximum must not be below the minimum");
        }
        if (terms.attributionDays() < 1 || terms.attributionDays() > 365) {
            throw new IllegalArgumentException("The attribution window must be between 1 and 365 days");
        }
        if (terms.priorContactDays() < 1 || terms.priorContactDays() > 90) {
            throw new IllegalArgumentException("The days to report a prior contact must be between 1 and 90");
        }
        if (terms.validFrom() == null || (terms.validUntil() != null && terms.validUntil().isBefore(terms.validFrom()))) {
            throw new IllegalArgumentException("The agreement ends before it starts");
        }
    }

    /** Signed, active and within its dates on this day (Costa Rica calendar). */
    public boolean payableAt(Instant at) {
        if (!active || signedAt == null || at == null) {
            return false;
        }
        LocalDate day = at.atZone(ZONE).toLocalDate();
        return !day.isBefore(validFrom) && (validUntil == null || !day.isAfter(validUntil));
    }

    public CommissionCalculator.Terms calculatorTerms() {
        return new CommissionCalculator.Terms(mode, requestFee, disbursementPct, leasingPct, minFee, maxFee);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBankId() {
        return bankId;
    }

    public String getReference() {
        return reference;
    }

    public RemunerationMode getMode() {
        return mode;
    }

    public BigDecimal getRequestFee() {
        return requestFee;
    }

    public BigDecimal getDisbursementPct() {
        return disbursementPct;
    }

    public BigDecimal getLeasingPct() {
        return leasingPct;
    }

    public BigDecimal getMinFee() {
        return minFee;
    }

    public BigDecimal getMaxFee() {
        return maxFee;
    }

    public int getAttributionDays() {
        return attributionDays;
    }

    public int getPriorContactDays() {
        return priorContactDays;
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

    public boolean isActive() {
        return active;
    }

    public String getNotes() {
        return notes;
    }
}
