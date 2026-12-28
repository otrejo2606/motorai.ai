package ai.motoria.promotion.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A featured placement bought by the seller (add-promocion-redes, design D2). It waits for its charge; once paid it runs
 * from {@code startsAt} to {@code endsAt}.
 */
@Entity
@Table(name = "listing_promotion", schema = "promotion")
public class ListingPromotion extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan", nullable = false, length = 20)
    private PromotionPlan plan;

    @Column(name = "days", nullable = false)
    private int days;

    @Column(name = "fee", nullable = false, precision = 12, scale = 2)
    private BigDecimal fee;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PromotionStatus status;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private PromotionSource source = PromotionSource.PAID;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ListingPromotion() {
    }

    public static ListingPromotion awaitingPayment(UUID listingId, UUID sellerId, PromotionPlan plan, BigDecimal fee,
                                                   String currency) {
        ListingPromotion promotion = new ListingPromotion();
        promotion.id = UUID.randomUUID();
        promotion.listingId = Objects.requireNonNull(listingId);
        promotion.sellerId = Objects.requireNonNull(sellerId);
        promotion.plan = Objects.requireNonNull(plan);
        promotion.days = plan.days();
        promotion.fee = Objects.requireNonNull(fee);
        promotion.currency = Objects.requireNonNull(currency);
        promotion.status = PromotionStatus.AWAITING_PAYMENT;
        return promotion;
    }

    /**
     * A placement Motoria gives (add-captacion-mercado D8): no fee, no charge, active from {@code from}.
     */
    public static ListingPromotion granted(UUID listingId, UUID sellerId, int days, PromotionSource source,
                                           String currency, Instant from) {
        if (source == PromotionSource.PAID) {
            throw new IllegalArgumentException("A granted placement cannot be PAID");
        }
        if (days < 1 || days > 30) {
            throw new IllegalArgumentException("days must be between 1 and 30");
        }
        ListingPromotion promotion = new ListingPromotion();
        promotion.id = UUID.randomUUID();
        promotion.listingId = Objects.requireNonNull(listingId);
        promotion.sellerId = Objects.requireNonNull(sellerId);
        promotion.plan = days <= PromotionPlan.FEATURED_7.days() ? PromotionPlan.FEATURED_7 : PromotionPlan.FEATURED_15;
        promotion.days = days;
        promotion.fee = BigDecimal.ZERO;
        promotion.currency = Objects.requireNonNull(currency);
        promotion.source = source;
        promotion.status = PromotionStatus.ACTIVE;
        promotion.startsAt = Objects.requireNonNull(from);
        promotion.endsAt = from.plus(Duration.ofDays(days));
        return promotion;
    }

    public void attachCharge(UUID chargeId) {
        if (status != PromotionStatus.AWAITING_PAYMENT || this.chargeId != null) {
            throw new IllegalStateException("Cannot attach a charge to a promotion in status " + status);
        }
        this.chargeId = Objects.requireNonNull(chargeId);
    }

    /**
     * The charge was paid: the placement starts at {@code from} (now, or when the current placement ends).
     *
     * @return false when this promotion was not waiting for that charge
     */
    public boolean activate(UUID paidChargeId, Instant from) {
        if (status != PromotionStatus.AWAITING_PAYMENT || !Objects.equals(chargeId, paidChargeId)) {
            return false;
        }
        status = PromotionStatus.ACTIVE;
        startsAt = Objects.requireNonNull(from);
        endsAt = from.plus(Duration.ofDays(days));
        return true;
    }

    public void cancelUnpaid(UUID unpaidChargeId) {
        if (status == PromotionStatus.AWAITING_PAYMENT && Objects.equals(chargeId, unpaidChargeId)) {
            status = PromotionStatus.CANCELLED;
        }
    }

    public boolean expireIfEnded(Instant now) {
        if (status == PromotionStatus.ACTIVE && endsAt != null && !endsAt.isAfter(now)) {
            status = PromotionStatus.EXPIRED;
            return true;
        }
        return false;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public PromotionPlan getPlan() {
        return plan;
    }

    public int getDays() {
        return days;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public String getCurrency() {
        return currency;
    }

    public PromotionStatus getStatus() {
        return status;
    }

    public PromotionSource getSource() {
        return source;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
