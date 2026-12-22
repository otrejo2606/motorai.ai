package ai.motoria.carservice.domain;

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
 * The quote of one partner for a request (add-servicios-carro, design D5). The row exists only for the partners the
 * request was sent to: a partner never sees other requests nor the other quotes.
 */
@Entity
@Table(name = "partner_quote", schema = "servicios")
public class PartnerQuote extends AuditableEntity {

    public static final BigDecimal MIN_PRICE = new BigDecimal("1000");

    @Id
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Column(name = "distance_km", precision = 6, scale = 1)
    private BigDecimal distanceKm;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private PartnerQuoteStatus status;

    @Column(name = "price", precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "work_days")
    private Integer workDays;

    @Column(name = "warranty", length = 200)
    private String warranty;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "answered_at")
    private Instant answeredAt;

    @Column(name = "answered_by")
    private UUID answeredBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartnerQuote() {
    }

    public static PartnerQuote sendTo(UUID requestId, UUID partnerId, BigDecimal distanceKm) {
        PartnerQuote quote = new PartnerQuote();
        quote.id = UUID.randomUUID();
        quote.requestId = Objects.requireNonNull(requestId);
        quote.partnerId = Objects.requireNonNull(partnerId);
        quote.distanceKm = distanceKm == null ? null : distanceKm.setScale(1, RoundingMode.HALF_UP);
        quote.status = PartnerQuoteStatus.PENDING;
        return quote;
    }

    public void answer(BigDecimal amount, int days, String warrantyText, String noteText, UUID operatorId,
                       Instant now) {
        ensure(status == PartnerQuoteStatus.PENDING || status == PartnerQuoteStatus.ANSWERED, "answer");
        if (amount == null || amount.compareTo(MIN_PRICE) < 0 || amount.compareTo(CarService.MAX_PRICE) > 0) {
            throw new IllegalArgumentException("price");
        }
        if (days < 1 || days > 90) {
            throw new IllegalArgumentException("workDays");
        }
        this.price = amount.setScale(0, RoundingMode.HALF_UP).setScale(2, RoundingMode.HALF_UP);
        this.workDays = days;
        this.warranty = CarService.text(warrantyText, 200);
        this.note = CarService.text(noteText, 500);
        this.answeredAt = now;
        this.answeredBy = operatorId;
        this.status = PartnerQuoteStatus.ANSWERED;
    }

    public void decline(String noteText, UUID operatorId, Instant now) {
        ensure(status == PartnerQuoteStatus.PENDING, "decline");
        this.note = CarService.text(noteText, 500);
        this.answeredAt = now;
        this.answeredBy = operatorId;
        this.status = PartnerQuoteStatus.DECLINED;
    }

    public void expire() {
        if (status == PartnerQuoteStatus.PENDING) {
            this.status = PartnerQuoteStatus.EXPIRED;
        }
    }

    public void accept() {
        ensure(status == PartnerQuoteStatus.ANSWERED, "accept");
        this.status = PartnerQuoteStatus.ACCEPTED;
    }

    public void notChosen() {
        if (status == PartnerQuoteStatus.ANSWERED || status == PartnerQuoteStatus.PENDING) {
            this.status = PartnerQuoteStatus.NOT_CHOSEN;
        }
    }

    /** The booking of this accepted quote was not paid: it can be chosen again. */
    public void reopen() {
        if (status == PartnerQuoteStatus.ACCEPTED || status == PartnerQuoteStatus.NOT_CHOSEN && price != null) {
            this.status = PartnerQuoteStatus.ANSWERED;
        }
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " a quote in status " + status);
        }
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

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public PartnerQuoteStatus getStatus() {
        return status;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public Integer getWorkDays() {
        return workDays;
    }

    public String getWarranty() {
        return warranty;
    }

    public String getNote() {
        return note;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }
}
