package ai.motoria.coverage.domain;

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
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Monthly reconciliation of one partner (design D6): accepted requests, closings, annulments, what is not attributable
 * and the expected amount. The partner confirms or disputes each line; the backoffice records the answer.
 */
@Entity
@Table(name = "reconciliation", schema = "coverage")
public class Reconciliation extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Column(name = "period", nullable = false, length = 7, updatable = false)
    private String period;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private ReconciliationStatus status;

    @Column(name = "expected_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal expectedTotal;

    @Column(name = "confirmed_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal confirmedTotal;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "accepted_requests", nullable = false)
    private int acceptedRequests;

    @Column(name = "closings", nullable = false)
    private int closings;

    @Column(name = "cancellations", nullable = false)
    private int cancellations;

    @Column(name = "not_attributable", nullable = false)
    private int notAttributable;

    @Column(name = "note", length = 1000)
    private String note;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Reconciliation() {
    }

    public static Reconciliation open(UUID partnerId, String period, String currency) {
        Reconciliation reconciliation = new Reconciliation();
        reconciliation.id = UUID.randomUUID();
        reconciliation.partnerId = Objects.requireNonNull(partnerId);
        reconciliation.period = Objects.requireNonNull(period);
        reconciliation.currency = currency == null ? "USD" : currency;
        reconciliation.status = ReconciliationStatus.DRAFT;
        reconciliation.expectedTotal = BigDecimal.ZERO;
        reconciliation.confirmedTotal = BigDecimal.ZERO;
        return reconciliation;
    }

    /** Recomputes the totals from the lines; only while it is a draft. */
    public void compute(List<AttributionEvent> lines, Instant now) {
        if (status != ReconciliationStatus.DRAFT) {
            throw new IllegalStateException("Only a draft reconciliation can be recomputed");
        }
        BigDecimal expected = BigDecimal.ZERO;
        BigDecimal confirmed = BigDecimal.ZERO;
        int contacts = 0;
        int closed = 0;
        int cancelled = 0;
        int outside = 0;
        for (AttributionEvent line : lines) {
            switch (line.getKind()) {
                case CONTACT -> contacts++;
                case CLOSING, RENEWAL -> closed++;
                case CANCELLATION -> cancelled++;
            }
            if (!line.isAttributable()) {
                outside++;
                continue;
            }
            BigDecimal amount = line.getKind() == AttributionKind.CANCELLATION
                    ? line.getExpectedAmount().negate() : line.getExpectedAmount();
            expected = expected.add(amount);
            if (line.getLineStatus() == LineStatus.CONFIRMED) {
                confirmed = confirmed.add(amount);
            }
        }
        this.expectedTotal = expected;
        this.confirmedTotal = confirmed;
        this.acceptedRequests = contacts;
        this.closings = closed;
        this.cancellations = cancelled;
        this.notAttributable = outside;
        this.generatedAt = now;
    }

    /** Totals of the partner's answers, recomputed after each confirmed or disputed line. */
    public void refreshConfirmed(List<AttributionEvent> lines) {
        BigDecimal confirmed = BigDecimal.ZERO;
        for (AttributionEvent line : lines) {
            if (line.isAttributable() && line.getLineStatus() == LineStatus.CONFIRMED) {
                confirmed = confirmed.add(line.getKind() == AttributionKind.CANCELLATION
                        ? line.getExpectedAmount().negate() : line.getExpectedAmount());
            }
        }
        this.confirmedTotal = confirmed;
    }

    public void moveTo(ReconciliationStatus next, String note) {
        boolean allowed = switch (status) {
            case DRAFT -> next == ReconciliationStatus.SENT;
            case SENT -> next == ReconciliationStatus.CONFIRMED || next == ReconciliationStatus.DISPUTED;
            case DISPUTED -> next == ReconciliationStatus.CONFIRMED || next == ReconciliationStatus.DRAFT;
            case CONFIRMED -> next == ReconciliationStatus.CLOSED;
            case CLOSED -> false;
        };
        if (!allowed) {
            throw new IllegalStateException("A reconciliation cannot go from " + status + " to " + next);
        }
        this.status = next;
        if (note != null && !note.isBlank()) {
            this.note = note.length() > 1000 ? note.substring(0, 1000) : note;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public String getPeriod() {
        return period;
    }

    public ReconciliationStatus getStatus() {
        return status;
    }

    public BigDecimal getExpectedTotal() {
        return expectedTotal;
    }

    public BigDecimal getConfirmedTotal() {
        return confirmedTotal;
    }

    public String getCurrency() {
        return currency;
    }

    public int getAcceptedRequests() {
        return acceptedRequests;
    }

    public int getClosings() {
        return closings;
    }

    public int getCancellations() {
        return cancellations;
    }

    public int getNotAttributable() {
        return notAttributable;
    }

    public String getNote() {
        return note;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }
}
