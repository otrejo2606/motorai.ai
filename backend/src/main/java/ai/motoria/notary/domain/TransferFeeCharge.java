package ai.motoria.notary.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** The share of the expenses one party pays online through the payment module (charge purpose NOTARY_FEES). */
@Entity
@Table(name = "transfer_fee_charge", schema = "notary")
public class TransferFeeCharge extends AuditableEntity {

    public static final String PENDING = "PENDING";
    public static final String PAID = "PAID";
    public static final String CLOSED = "CLOSED";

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

    public void paid(Instant now) {
        this.status = PAID;
        this.paidAt = now;
    }

    public void closeUnpaid() {
        if (PENDING.equals(status)) {
            this.status = CLOSED;
        }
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
}
