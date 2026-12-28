package ai.motoria.notary.domain;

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
import java.util.Objects;
import java.util.UUID;

/**
 * The share of the expenses one party pays online through the payment module (charge purpose NOTARY_FEES).
 * <pre>
 * PENDING → PAID | CLOSED
 * PAID → REFUNDED (cancelled before the notary sent a draft: everything back)
 *      → HELD (cancelled after the draft: registry, stamps and tax back; the notary fees wait for the backoffice)
 * HELD → RETAINED (the backoffice gives the fees to the notary) | REFUNDED (the backoffice gives them back)
 * </pre>
 */
@Entity
@Table(name = "transfer_fee_charge", schema = "notary")
public class TransferFeeCharge extends AuditableEntity {

    public static final String PENDING = "PENDING";
    public static final String PAID = "PAID";
    public static final String CLOSED = "CLOSED";
    public static final String REFUNDED = "REFUNDED";
    public static final String HELD = "HELD";
    public static final String RETAINED = "RETAINED";

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "transfer_id", nullable = false, updatable = false)
    private UUID transferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "party", nullable = false, updatable = false, length = 10)
    private TransferParty party;

    @Column(name = "amount", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, updatable = false, length = 3)
    private String currency;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "status", nullable = false, length = 10)
    private String status;

    @Column(name = "paid_at")
    private Instant paidAt;

    /** Notary fees (and their VAT) kept from the refund of a cancelled file until the backoffice decides. */
    @Column(name = "retained_amount", precision = 15, scale = 2)
    private BigDecimal retainedAmount;

    @Column(name = "retention_note", length = 500)
    private String retentionNote;

    @Column(name = "retention_decided_by", length = 255)
    private String retentionDecidedBy;

    @Column(name = "retention_decided_at")
    private Instant retentionDecidedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected TransferFeeCharge() {
    }

    public static TransferFeeCharge open(UUID transferId, TransferParty party, BigDecimal amount, String currency) {
        TransferFeeCharge charge = new TransferFeeCharge();
        charge.id = UUID.randomUUID();
        charge.transferId = Objects.requireNonNull(transferId);
        charge.party = Objects.requireNonNull(party);
        charge.amount = Objects.requireNonNull(amount);
        charge.currency = Objects.requireNonNull(currency);
        charge.status = PENDING;
        return charge;
    }

    public void linkCharge(UUID charge) {
        this.chargeId = charge;
    }

    /** Only a PENDING share becomes PAID; false for anything else (the payment module then refunds). */
    public boolean paid(Instant now) {
        if (!PENDING.equals(status)) {
            return false;
        }
        this.status = PAID;
        this.paidAt = now;
        return true;
    }

    /** @return true when it was PENDING and is closed now (its charge must stop taking payments) */
    public boolean closeUnpaid() {
        if (PENDING.equals(status)) {
            this.status = CLOSED;
            return true;
        }
        return false;
    }

    /** The file was cancelled: everything paid goes back. */
    public void refunded() {
        if (PAID.equals(status) || HELD.equals(status)) {
            this.status = REFUNDED;
        }
    }

    /** The file was cancelled after the draft: the notary fees are kept until the backoffice decides. */
    public void hold(BigDecimal retained, String note) {
        if (!PAID.equals(status)) {
            throw new IllegalStateException("Only a paid share can be held");
        }
        this.status = HELD;
        this.retainedAmount = Objects.requireNonNull(retained);
        this.retentionNote = note == null || note.length() <= 500 ? note : note.substring(0, 500);
    }

    /** Backoffice decision on the held fees: to the notary (RETAINED) or back to the payer (REFUNDED). */
    public void decideRetention(boolean toNotary, String note, String by, Instant now) {
        if (!HELD.equals(status)) {
            throw new IllegalStateException("Nothing is held");
        }
        this.status = toNotary ? RETAINED : REFUNDED;
        this.retentionNote = note == null || note.length() <= 500 ? note : note.substring(0, 500);
        this.retentionDecidedBy = by;
        this.retentionDecidedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransferId() {
        return transferId;
    }

    public TransferParty getParty() {
        return party;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public String getStatus() {
        return status;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public BigDecimal getRetainedAmount() {
        return retainedAmount;
    }

    public String getRetentionNote() {
        return retentionNote;
    }

    public String getRetentionDecidedBy() {
        return retentionDecidedBy;
    }

    public Instant getRetentionDecidedAt() {
        return retentionDecidedAt;
    }
}
