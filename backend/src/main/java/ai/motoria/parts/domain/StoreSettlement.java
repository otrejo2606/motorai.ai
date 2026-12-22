package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Payment to one store for a closed period (add-marketplace-accesorios), following the settlement pattern of the
 * banks: the movements not yet settled up to the end of the period. Net = sales − commission − refunds; the backoffice
 * closes it registering the bank transfer (reference and date). A negative net is owed by the store (commissions of
 * orders paid at the store) and is closed the same way when the store pays.
 */
@Entity
@Table(name = "settlement", schema = "parts")
public class StoreSettlement extends AuditableEntity {

    public static final String ISSUED = "ISSUED";
    public static final String PAID = "PAID";

    @Id
    private UUID id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "period", nullable = false, length = 10, updatable = false)
    private String period;

    @Column(name = "status", nullable = false, length = 12)
    private String status;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "sales_total", nullable = false, precision = 16, scale = 2)
    private BigDecimal salesTotal;

    @Column(name = "commission_total", nullable = false, precision = 16, scale = 2)
    private BigDecimal commissionTotal;

    @Column(name = "refunds_total", nullable = false, precision = 16, scale = 2)
    private BigDecimal refundsTotal;

    @Column(name = "net_amount", nullable = false, precision = 16, scale = 2)
    private BigDecimal netAmount;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "paid_by", length = 255)
    private String paidBy;

    @Column(name = "transfer_reference", length = 80)
    private String transferReference;

    @Column(name = "transfer_date")
    private LocalDate transferDate;

    @Column(name = "note", length = 1000)
    private String note;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected StoreSettlement() {
    }

    public static StoreSettlement issue(UUID storeId, SettlementPeriod period, List<StoreLedgerEntry> lines,
                                        Instant now) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("A settlement needs at least one line");
        }
        StoreSettlement settlement = new StoreSettlement();
        settlement.id = UUID.randomUUID();
        settlement.storeId = Objects.requireNonNull(storeId);
        settlement.period = period.toString();
        settlement.status = ISSUED;
        settlement.currency = "CRC";
        settlement.salesTotal = sum(lines, LedgerKind.SALE);
        settlement.commissionTotal = sum(lines, LedgerKind.COMMISSION).add(sum(lines, LedgerKind.COMMISSION_REVERSAL))
                .negate();
        settlement.refundsTotal = sum(lines, LedgerKind.REFUND).negate();
        settlement.netAmount = lines.stream().map(StoreLedgerEntry::getAmount).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        settlement.lineCount = lines.size();
        settlement.generatedAt = now;
        lines.forEach(line -> line.settle(settlement.id));
        return settlement;
    }

    private static BigDecimal sum(List<StoreLedgerEntry> lines, LedgerKind kind) {
        return lines.stream().filter(line -> line.getKind() == kind).map(StoreLedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** The backoffice registers the bank transfer that pays (or collects) the settlement. */
    public void markPaid(String reference, LocalDate date, String by, String text, Instant at) {
        if (PAID.equals(status)) {
            throw new IllegalStateException("The settlement is already paid");
        }
        String cleanReference = PartOffer.text(reference, 80);
        if (cleanReference == null) {
            throw new IllegalArgumentException("transferReference");
        }
        if (date == null) {
            throw new IllegalArgumentException("transferDate");
        }
        status = PAID;
        transferReference = cleanReference;
        transferDate = date;
        paidBy = Objects.requireNonNull(by);
        paidAt = at;
        note = PartOffer.text(text, 1000);
    }

    public UUID getId() {
        return id;
    }

    public UUID getStoreId() {
        return storeId;
    }

    public String getPeriod() {
        return period;
    }

    public String getStatus() {
        return status;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getSalesTotal() {
        return salesTotal;
    }

    public BigDecimal getCommissionTotal() {
        return commissionTotal;
    }

    public BigDecimal getRefundsTotal() {
        return refundsTotal;
    }

    public BigDecimal getNetAmount() {
        return netAmount;
    }

    public int getLineCount() {
        return lineCount;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public String getPaidBy() {
        return paidBy;
    }

    public String getTransferReference() {
        return transferReference;
    }

    public LocalDate getTransferDate() {
        return transferDate;
    }

    public String getNote() {
        return note;
    }
}
