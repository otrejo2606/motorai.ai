package ai.motoria.payment.domain;

import ai.motoria.common.domain.ChargePurpose;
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
 * A charge of a Motoria fee. Amount and currency are fixed when it opens and a provider event is accepted only if it
 * reports exactly them. Transitions are guarded here; the database repeats them as CHECK constraints (V60).
 */
@Entity
@Table(name = "charge", schema = "payment")
public class Charge extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30)
    private ChargePurpose purpose;

    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    @Column(name = "payer_id", nullable = false)
    private UUID payerId;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "description", nullable = false, length = 140)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ChargeStatus status;

    @Column(name = "provider", nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_ref", length = 120)
    private String providerRef;

    @Column(name = "checkout_url", length = 1000)
    private String checkoutUrl;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "refund_reason", length = 300)
    private String refundReason;

    @Column(name = "refunded_at")
    private Instant refundedAt;

    @Column(name = "invoice_key", length = 60)
    private String invoiceKey;

    @Column(name = "invoice_url", length = 1000)
    private String invoiceUrl;

    @Column(name = "credit_note_key", length = 60)
    private String creditNoteKey;

    @Column(name = "credit_note_url", length = 1000)
    private String creditNoteUrl;

    /** Amount of the refund in course or of the last one; null (charges before V104) is the whole amount. */
    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    /** Sum of the refunds accepted so far; null (charges before V104) with REFUNDED means the whole amount. */
    @Column(name = "refunded_total", precision = 12, scale = 2)
    private BigDecimal refundedTotal;

    /** Last time the provider was asked about this charge and answered that there is no payment (V113). */
    @Column(name = "reconciled_at")
    private Instant reconciledAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Charge() {
    }

    public static Charge open(ChargePurpose purpose, UUID referenceId, UUID payerId, BigDecimal amount, String currency,
                              String description, String provider, Instant expiresAt) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("A charge needs a positive amount");
        }
        Charge charge = new Charge();
        charge.id = UUID.randomUUID();
        charge.purpose = Objects.requireNonNull(purpose);
        charge.referenceId = Objects.requireNonNull(referenceId);
        charge.payerId = Objects.requireNonNull(payerId);
        charge.amount = amount;
        charge.currency = Objects.requireNonNull(currency);
        charge.description = Objects.requireNonNull(description);
        charge.provider = Objects.requireNonNull(provider);
        charge.expiresAt = Objects.requireNonNull(expiresAt);
        charge.status = ChargeStatus.PENDING;
        return charge;
    }

    public void attachCheckout(String providerRef, String checkoutUrl) {
        ensure(status == ChargeStatus.PENDING, "attach a checkout");
        this.providerRef = Objects.requireNonNull(providerRef);
        this.checkoutUrl = Objects.requireNonNull(checkoutUrl);
    }

    /**
     * The provider's reference of the payment once it is known (for example the transaction id that a refund needs).
     * Blank or oversized references are ignored: the checkout reference stays.
     */
    public void recordProviderRef(String reference) {
        if (reference != null && !reference.isBlank() && reference.length() <= 120) {
            this.providerRef = reference;
        }
    }

    /** Same amount and currency as the charge; anything else is never treated as a payment of this charge. */
    public boolean matches(BigDecimal reportedAmount, String reportedCurrency) {
        return reportedAmount != null && amount.compareTo(reportedAmount) == 0 && currency.equalsIgnoreCase(reportedCurrency);
    }

    public void markPaid(Instant now) {
        ensure(status == ChargeStatus.PENDING, "mark paid");
        status = ChargeStatus.PAID;
        paidAt = now;
    }

    public void markFailed(Instant now) {
        ensure(status == ChargeStatus.PENDING, "mark failed");
        status = ChargeStatus.FAILED;
        closedAt = now;
    }

    public void expire(Instant now) {
        ensure(status == ChargeStatus.PENDING, "expire");
        status = ChargeStatus.EXPIRED;
        closedAt = now;
    }

    /**
     * Money received that Motoria must give back: from PAID (service not delivered, ADMIN decision) or from a closed
     * charge that was paid late. Gives back everything not refunded yet.
     */
    public void requireRefund(String reason, Instant now) {
        requireRefund(reason, null, now);
    }

    /**
     * Gives back part of the money ({@code part}, null for everything not refunded yet). A charge refunded in part may be
     * refunded again up to its amount (for example the notary fees a cancelled transfer kept for a decision).
     */
    public void requireRefund(String reason, BigDecimal part, Instant now) {
        boolean again = status == ChargeStatus.REFUNDED && refundedTotal != null
                && refundedTotal.compareTo(amount) < 0;
        ensure(status == ChargeStatus.PAID || status == ChargeStatus.EXPIRED || status == ChargeStatus.FAILED
                || status == ChargeStatus.PENDING || again, "require a refund");
        BigDecimal remaining = refundable();
        BigDecimal value = part == null ? remaining : part;
        if (value.signum() <= 0 || value.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("The refund must be positive and at most " + remaining);
        }
        if (paidAt == null) {
            paidAt = now;
        }
        status = ChargeStatus.REFUND_PENDING;
        refundAmount = value;
        refundReason = truncate(reason);
    }

    public void markRefunded(Instant now) {
        ensure(status == ChargeStatus.REFUND_PENDING, "mark refunded");
        status = ChargeStatus.REFUNDED;
        refundedTotal = (refundedTotal == null ? BigDecimal.ZERO : refundedTotal).add(currentRefund());
        refundedAt = now;
        closedAt = now;
    }

    /** What a new refund may still give back. */
    public BigDecimal refundable() {
        if (status == ChargeStatus.REFUNDED && refundedTotal == null) {
            return BigDecimal.ZERO;
        }
        return amount.subtract(refundedTotal == null ? BigDecimal.ZERO : refundedTotal);
    }

    /** Amount of the refund in course (the whole amount for charges before V104). */
    public BigDecimal currentRefund() {
        return refundAmount == null ? amount : refundAmount;
    }

    /**
     * Electronic invoice issued by OmniaBrain for the payment (add-integracion-omniabrain D3). Only a charge that was
     * paid can have one; a later event with the same key is a no-op.
     */
    public void attachInvoice(String key, String url) {
        ensure(paidAt != null, "attach an invoice to");
        if (key != null && !key.isBlank()) {
            this.invoiceKey = limit(key.strip(), 60);
        }
        if (url != null && !url.isBlank()) {
            this.invoiceUrl = limit(url.strip(), 1000);
        }
    }

    /** Credit note issued by OmniaBrain for the refund. */
    public void attachCreditNote(String key, String url) {
        ensure(status == ChargeStatus.REFUND_PENDING || status == ChargeStatus.REFUNDED, "attach a credit note to");
        if (key != null && !key.isBlank()) {
            this.creditNoteKey = limit(key.strip(), 60);
        }
        if (url != null && !url.isBlank()) {
            this.creditNoteUrl = limit(url.strip(), 1000);
        }
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    public boolean isExpired(Instant now) {
        return status == ChargeStatus.PENDING && expiresAt.isBefore(now);
    }

    private static String truncate(String reason) {
        String value = reason == null || reason.isBlank() ? "-" : reason.strip();
        return value.length() > 300 ? value.substring(0, 300) : value;
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " a charge in status " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public ChargePurpose getPurpose() {
        return purpose;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public UUID getPayerId() {
        return payerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDescription() {
        return description;
    }

    public ChargeStatus getStatus() {
        return status;
    }

    public String getProvider() {
        return provider;
    }

    public String getProviderRef() {
        return providerRef;
    }

    public String getCheckoutUrl() {
        return checkoutUrl;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getRefundReason() {
        return refundReason;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public BigDecimal getRefundedTotal() {
        return refundedTotal;
    }

    public Instant getReconciledAt() {
        return reconciledAt;
    }

    public Instant getRefundedAt() {
        return refundedAt;
    }

    public String getInvoiceKey() {
        return invoiceKey;
    }

    public String getInvoiceUrl() {
        return invoiceUrl;
    }

    public String getCreditNoteKey() {
        return creditNoteKey;
    }

    public String getCreditNoteUrl() {
        return creditNoteUrl;
    }
}
