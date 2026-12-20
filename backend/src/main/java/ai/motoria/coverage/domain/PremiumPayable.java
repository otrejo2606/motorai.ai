package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Premium Motoria owes the insurer for an included warranty activated by a sale (design D11). */
@Entity
@Table(name = "premium_payable", schema = "coverage")
public class PremiumPayable extends AuditableEntity {

    public static final String PENDING = "PENDING";
    public static final String PAID = "PAID";

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "included_warranty_id", nullable = false, updatable = false)
    private UUID includedWarrantyId;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "due_at", nullable = false)
    private Instant dueAt;

    @Column(name = "status", nullable = false, length = 10)
    private String status;

    @Column(name = "paid_at")
    private Instant paidAt;

    protected PremiumPayable() {
    }

    public static PremiumPayable owe(UUID includedWarrantyId, UUID partnerId, BigDecimal amount, String currency,
                                     Instant dueAt) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Invalid premium");
        }
        PremiumPayable premium = new PremiumPayable();
        premium.id = UUID.randomUUID();
        premium.includedWarrantyId = Objects.requireNonNull(includedWarrantyId);
        premium.partnerId = partnerId;
        premium.amount = amount;
        premium.currency = Objects.requireNonNull(currency);
        premium.dueAt = Objects.requireNonNull(dueAt);
        premium.status = PENDING;
        return premium;
    }

    public void markPaid(Instant now) {
        if (PAID.equals(status)) {
            throw new IllegalStateException("The premium is already paid");
        }
        status = PAID;
        paidAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getIncludedWarrantyId() {
        return includedWarrantyId;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getDueAt() {
        return dueAt;
    }

    public String getStatus() {
        return status;
    }

    public Instant getPaidAt() {
        return paidAt;
    }
}
