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

    /**
     * Number of the refund in course or of the last one (1 for the first refund of the charge). With the charge id it
     * identifies one refund before the provider, so a retry is told apart from a new partial refund (V113).
     */
    @Column(name = "refund_seq", nullable = false)
    private int refundSeq;

    /** Times the refund in course was sent to the provider without being accepted (V113). */
    @Column(name = "refund_attempts", nullable = false)
    private int refundAttempts;

    /** When the refund in course may be sent again; null means now (V113). */
    @Column(name = "refund_next_attempt_at")
    private Instant refundNextAttemptAt;

    /** Refunds asked while another one was in course: they start when it is accepted (V113). */
    @Column(name = "refund_queued", precision = 12, scale = 2)
    private BigDecimal refundQueued;

    @Column(name = "refund_queued_reason", length = 300)
    private String refundQueuedReason;

    /**
     * What the provider reported as received when it is not the amount of the charge (a partial approval, V113): that
     * is what goes back, never the amount of the charge. Null when the payment matched.
     */
    @Column(name = "received_amount", precision = 12, scale = 2)
    private BigDecimal receivedAmount;

    @Column(name = "received_currency", length = 3)
    private String receivedCurrency;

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
     * The provider reported a payment that is not the amount (or currency) of the charge. It is never taken as the
     * payment of the charge; it is recorded so that exactly what was received goes back.
     */
    public void recordReceived(BigDecimal reportedAmount, String reportedCurrency) {
        if (reportedAmount == null || reportedAmount.signum() <= 0
                || reportedAmount.precision() - reportedAmount.scale() > 10) {
            return;
        }
        this.receivedAmount = reportedAmount.setScale(2, java.math.RoundingMode.HALF_UP);
        if (reportedCurrency != null && reportedCurrency.matches("[A-Za-z]{3}")) {
            this.receivedCurrency = reportedCurrency.toUpperCase(java.util.Locale.ROOT);
        }
    }

    /** What the payer really paid: the amount of the charge unless the provider reported another one. */
    public BigDecimal paidAmount() {
        return receivedAmount == null ? amount : receivedAmount;
    }

    /** Currency of the refunds: the one of the money received. */
    public String refundCurrency() {
        return receivedCurrency == null ? currency : receivedCurrency;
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
     * refunded again up to what was paid (for example the notary fees a cancelled transfer kept for a decision). While
     * a refund is in course (REFUND_PENDING) another one is queued and starts when the first is accepted, so the
     * module that asks for it never has to wait or retry.
     */
    public void requireRefund(String reason, BigDecimal part, Instant now) {
        if (status == ChargeStatus.REFUND_PENDING) {
            queueRefund(reason, part);
            return;
        }
        boolean again = status == ChargeStatus.REFUNDED && refundedTotal != null
                && refundedTotal.compareTo(paidAmount()) < 0;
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
        startRefund(value, truncate(reason), now);
    }

    private void queueRefund(String reason, BigDecimal part) {
        BigDecimal queued = refundQueued == null ? BigDecimal.ZERO : refundQueued;
        BigDecimal remaining = refundable().subtract(currentRefund()).subtract(queued);
        if (part == null && remaining.signum() <= 0) {
            // Everything not refunded yet is already on its way back.
            return;
        }
        BigDecimal value = part == null ? remaining : part;
        if (value.signum() <= 0 || value.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("The refund must be positive and at most " + remaining.max(BigDecimal.ZERO));
        }
        refundQueued = queued.add(value);
        refundQueuedReason = truncate(reason);
    }

    private void startRefund(BigDecimal value, String reason, Instant now) {
        status = ChargeStatus.REFUND_PENDING;
        refundAmount = value;
        refundReason = reason;
        refundSeq = refundSeq + 1;
        refundAttempts = 0;
        refundNextAttemptAt = now;
    }

    public void markRefunded(Instant now) {
        ensure(status == ChargeStatus.REFUND_PENDING, "mark refunded");
        status = ChargeStatus.REFUNDED;
        refundedTotal = (refundedTotal == null ? BigDecimal.ZERO : refundedTotal).add(currentRefund());
        refundedAt = now;
        closedAt = now;
        refundAttempts = 0;
        refundNextAttemptAt = null;
        BigDecimal next = refundQueued == null ? BigDecimal.ZERO : refundQueued.min(refundable());
        String nextReason = refundQueuedReason == null ? refundReason : refundQueuedReason;
        refundQueued = null;
        refundQueuedReason = null;
        if (next.signum() > 0) {
            // A refund asked while this one was in course: it goes to the provider as a refund of its own.
            startRefund(next, nextReason, now);
        }
    }

    /** What a new refund may still give back. */
    public BigDecimal refundable() {
        if (status == ChargeStatus.REFUNDED && refundedTotal == null) {
            return BigDecimal.ZERO;
        }
        return paidAmount().subtract(refundedTotal == null ? BigDecimal.ZERO : refundedTotal);
    }

    /** Amount of the refund in course (everything that was paid for charges before V104). */
    public BigDecimal currentRefund() {
        return refundAmount == null ? paidAmount() : refundAmount;
    }

    /** Number of the refund in course, 1 for the first one (also for refunds that started before V113). */
    public int refundSequence() {
        return Math.max(1, refundSeq);
    }

    /** Whether the refund in course may be sent to the provider now. */
    public boolean refundDue(Instant now) {
        return status == ChargeStatus.REFUND_PENDING && (refundNextAttemptAt == null || !refundNextAttemptAt.isAfter(now));
    }

    /**
     * The refund in course is about to be sent: counts the attempt and sets when it may be sent again if this one is
     * not accepted.
     *
     * @return the number of this attempt
     */
    public int beginRefundAttempt(Instant now, java.time.Duration retryAfter) {
        ensure(status == ChargeStatus.REFUND_PENDING, "attempt the refund of");
        refundAttempts = refundAttempts + 1;
        refundNextAttemptAt = now.plus(retryAfter);
        return refundAttempts;
    }

    /**
     * The provider took the request and will confirm the refund by its own means: it keeps being asked from time to
     * time and never counts as exhausted.
     */
    public void keepRefundWaiting(int maxAttempts) {
        refundAttempts = Math.max(0, Math.min(refundAttempts, maxAttempts - 1));
    }

    /** An ADMIN asks to send the refund in course again now (for example after its automatic retries ran out). */
    public void retryRefundNow(Instant now) {
        ensure(status == ChargeStatus.REFUND_PENDING, "retry the refund of");
        refundAttempts = 0;
        refundNextAttemptAt = now;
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

    /**
     * Key of the receipt the tax authority accepted. Unlike {@link #attachInvoice} it does not need the charge to be paid:
     * the provider does not guarantee the order of its messages and this one may arrive before the payment.
     */
    public void recordInvoiceKey(String key) {
        if (key != null && !key.isBlank()) {
            this.invoiceKey = limit(key.strip(), 60);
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

    public int getRefundAttempts() {
        return refundAttempts;
    }

    public Instant getRefundNextAttemptAt() {
        return refundNextAttemptAt;
    }

    public BigDecimal getRefundQueued() {
        return refundQueued;
    }

    public BigDecimal getReceivedAmount() {
        return receivedAmount;
    }

    public String getReceivedCurrency() {
        return receivedCurrency;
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
