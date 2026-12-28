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
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Monthly settlement of one bank (add-estudio-crediticio D13): the commissions accrued in the month, in USD, sent to
 * OmniaBrain (which invoices and collects) and marked reconciled by the backoffice once the bank confirms it.
 */
@Entity
@Table(name = "settlement", schema = "financing")
public class FinancingSettlement extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "bank_id", nullable = false, updatable = false)
    private UUID bankId;

    @Column(name = "period", nullable = false, length = 7, updatable = false)
    private String period;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private SettlementStatus status;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "reconciled_at")
    private Instant reconciledAt;

    @Column(name = "reconciled_by", length = 255)
    private String reconciledBy;

    @Column(name = "reconcile_note", length = 1000)
    private String reconcileNote;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected FinancingSettlement() {
    }

    /** Issues the settlement with its lines; each commission is linked to it. */
    public static FinancingSettlement issue(UUID bankId, YearMonth period, List<CreditCommission> lines, Instant now) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("A settlement needs at least one line");
        }
        FinancingSettlement settlement = new FinancingSettlement();
        settlement.id = UUID.randomUUID();
        settlement.bankId = Objects.requireNonNull(bankId);
        settlement.period = period.toString();
        settlement.status = SettlementStatus.ISSUED;
        settlement.currency = "USD";
        settlement.totalAmount = lines.stream().map(CreditCommission::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        settlement.lineCount = lines.size();
        settlement.generatedAt = now;
        lines.forEach(line -> line.settle(settlement.id));
        return settlement;
    }

    public void markSent(Instant at) {
        this.sentAt = at;
    }

    public void reconcile(String by, String note, Instant at) {
        if (status == SettlementStatus.RECONCILED) {
            throw new IllegalStateException("The settlement is already reconciled");
        }
        this.status = SettlementStatus.RECONCILED;
        this.reconciledAt = at;
        this.reconciledBy = by;
        this.reconcileNote = note == null || note.isBlank() ? null : note.strip();
    }

    public UUID getId() {
        return id;
    }

    public UUID getBankId() {
        return bankId;
    }

    public String getPeriod() {
        return period;
    }

    public SettlementStatus getStatus() {
        return status;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public int getLineCount() {
        return lineCount;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public Instant getReconciledAt() {
        return reconciledAt;
    }

    public String getReconciledBy() {
        return reconciledBy;
    }

    public String getReconcileNote() {
        return reconcileNote;
    }
}
