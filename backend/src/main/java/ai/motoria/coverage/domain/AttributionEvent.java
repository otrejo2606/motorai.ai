package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Objects;
import java.util.UUID;

/**
 * A remunerable event of a request with its expected amount (design D6): contact, closing, renewal or cancellation.
 * Not attributable events stay recorded with zero and the reason, so the partner sees them in the reconciliation.
 */
@Entity
@Table(name = "attribution_event", schema = "coverage")
public class AttributionEvent extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Column(name = "agreement_id", updatable = false)
    private UUID agreementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20, updatable = false)
    private AttributionKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_event", length = 30)
    private RuleEvent ruleEvent;

    @Column(name = "base_amount", precision = 14, scale = 2)
    private BigDecimal baseAmount;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "expected_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal expectedAmount;

    @Column(name = "attributable", nullable = false)
    private boolean attributable;

    @Column(name = "reason", length = 60)
    private String reason;

    @Column(name = "period", nullable = false, length = 7)
    private String period;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "reconciliation_id")
    private UUID reconciliationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "line_status", nullable = false, length = 12)
    private LineStatus lineStatus;

    @Column(name = "line_note", length = 500)
    private String lineNote;

    protected AttributionEvent() {
    }

    public static AttributionEvent record(PartnerRequest request, AttributionKind kind, RuleEvent ruleEvent,
                                          BigDecimal baseAmount, String currency, AttributionPolicy.Decision decision,
                                          BigDecimal expected, Instant occurredAt) {
        AttributionEvent event = new AttributionEvent();
        event.id = UUID.randomUUID();
        event.requestId = request.getId();
        event.partnerId = request.getPartnerId();
        event.agreementId = request.getAgreementId();
        event.kind = Objects.requireNonNull(kind);
        event.ruleEvent = ruleEvent;
        event.baseAmount = baseAmount;
        event.currency = currency;
        event.attributable = decision.attributable();
        event.reason = decision.reason() == null ? null : decision.reason().name();
        event.expectedAmount = decision.attributable() && expected != null ? expected : BigDecimal.ZERO.setScale(2);
        event.occurredAt = Objects.requireNonNull(occurredAt);
        event.period = YearMonth.from(occurredAt.atZone(Agreement.ZONE)).toString();
        event.lineStatus = LineStatus.PENDING;
        return event;
    }

    public void reconcile(UUID reconciliationId) {
        this.reconciliationId = reconciliationId;
    }

    public void answer(LineStatus status, String note) {
        this.lineStatus = Objects.requireNonNull(status);
        this.lineNote = note == null || note.isBlank() ? null : note.length() > 500 ? note.substring(0, 500) : note;
    }

    public UUID getId() {
        return id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getAgreementId() {
        return agreementId;
    }

    public AttributionKind getKind() {
        return kind;
    }

    public RuleEvent getRuleEvent() {
        return ruleEvent;
    }

    public BigDecimal getBaseAmount() {
        return baseAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getExpectedAmount() {
        return expectedAmount;
    }

    public boolean isAttributable() {
        return attributable;
    }

    public String getReason() {
        return reason;
    }

    public String getPeriod() {
        return period;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getReconciliationId() {
        return reconciliationId;
    }

    public LineStatus getLineStatus() {
        return lineStatus;
    }

    public String getLineNote() {
        return lineNote;
    }
}
