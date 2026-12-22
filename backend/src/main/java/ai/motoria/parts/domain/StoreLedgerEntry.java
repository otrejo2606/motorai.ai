package ai.motoria.parts.domain;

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
import java.util.Objects;
import java.util.UUID;

/**
 * A movement of a store's account for one order (add-marketplace-accesorios), signed from the store's point of view:
 * SALE and COMMISSION_REVERSAL add, COMMISSION and REFUND subtract. It belongs to the settlement of the period it was
 * accrued in; if that period was already settled it goes to the next one.
 */
@Entity
@Table(name = "ledger_entry", schema = "parts")
public class StoreLedgerEntry extends AuditableEntity {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Id
    private UUID id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20, updatable = false)
    private LedgerKind kind;

    @Column(name = "base_amount", nullable = false, precision = 14, scale = 0, updatable = false)
    private BigDecimal baseAmount;

    @Column(name = "rate_pct", precision = 5, scale = 2, updatable = false)
    private BigDecimal ratePct;

    @Column(name = "amount", nullable = false, precision = 14, scale = 2, updatable = false)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "accrued_at", nullable = false, updatable = false)
    private Instant accruedAt;

    @Column(name = "settlement_id")
    private UUID settlementId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected StoreLedgerEntry() {
    }

    /** What Motoria collected online for a completed order (owed to the store). */
    public static StoreLedgerEntry sale(PartsOrder order, Instant at) {
        return entry(order, LedgerKind.SALE, order.getTotal(), null, order.getTotal(), at);
    }

    /**
     * Motoria's fee for a completed order, already computed per product category ({@code amount} positive; stored
     * negative).
     */
    public static StoreLedgerEntry commission(PartsOrder order, BigDecimal base, BigDecimal ratePct, BigDecimal amount,
                                              Instant at) {
        return entry(order, LedgerKind.COMMISSION, base, ratePct, amount.negate(), at);
    }

    /** A completed order refunded later: the sale and the fee are reversed. */
    public static StoreLedgerEntry refund(PartsOrder order, Instant at) {
        return entry(order, LedgerKind.REFUND, order.getTotal(), null, order.getTotal().negate(), at);
    }

    /**
     * The refund of a completed order as the exact reverse of its SALE. The total of an order may have grown after the
     * sale was booked (it forfeited a kit discount, audit S6): that difference never was the store's.
     */
    public static StoreLedgerEntry refund(PartsOrder order, StoreLedgerEntry sale, Instant at) {
        if (sale == null) {
            return refund(order, at);
        }
        return entry(order, LedgerKind.REFUND, sale.baseAmount, null, sale.amount.negate(), at);
    }

    public static StoreLedgerEntry commissionReversal(StoreLedgerEntry commission, Instant at) {
        StoreLedgerEntry entry = new StoreLedgerEntry();
        entry.id = UUID.randomUUID();
        entry.storeId = commission.storeId;
        entry.orderId = commission.orderId;
        entry.kind = LedgerKind.COMMISSION_REVERSAL;
        entry.baseAmount = commission.baseAmount;
        entry.ratePct = commission.ratePct;
        entry.amount = commission.amount.negate();
        entry.currency = commission.currency;
        entry.accruedAt = at;
        return entry;
    }

    private static StoreLedgerEntry entry(PartsOrder order, LedgerKind kind, BigDecimal base, BigDecimal rate,
                                          BigDecimal amount, Instant at) {
        StoreLedgerEntry entry = new StoreLedgerEntry();
        entry.id = UUID.randomUUID();
        entry.storeId = order.getStoreId();
        entry.orderId = order.getId();
        entry.kind = kind;
        entry.baseAmount = base;
        entry.ratePct = rate;
        entry.amount = amount.setScale(2, RoundingMode.HALF_UP);
        entry.currency = order.getCurrency();
        entry.accruedAt = Objects.requireNonNull(at);
        return entry;
    }

    /** Fee of a base at a percentage, rounded to cents. */
    public static BigDecimal feeOf(BigDecimal base, BigDecimal ratePct) {
        return base.multiply(ratePct).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    void settle(UUID settlement) {
        if (settlementId != null) {
            throw new IllegalStateException("Already settled");
        }
        this.settlementId = Objects.requireNonNull(settlement);
    }

    public UUID getId() {
        return id;
    }

    public UUID getStoreId() {
        return storeId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public LedgerKind getKind() {
        return kind;
    }

    public BigDecimal getBaseAmount() {
        return baseAmount;
    }

    public BigDecimal getRatePct() {
        return ratePct;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getAccruedAt() {
        return accruedAt;
    }

    public UUID getSettlementId() {
        return settlementId;
    }
}
