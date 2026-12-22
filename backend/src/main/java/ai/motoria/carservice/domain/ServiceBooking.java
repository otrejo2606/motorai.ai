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
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A service booked on a partner's agenda (add-servicios-carro, design D3). Created PENDING_PAYMENT holding the slot
 * until {@code holdUntil}; the payment module confirms it. A booking of a mixed pack or of a product with its
 * installation shares the charge of its purchase ({@code purchaseId}) with the products.
 */
@Entity
@Table(name = "booking", schema = "servicios")
public class ServiceBooking extends AuditableEntity {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 12, updatable = false)
    private String code;

    @Column(name = "service_id", nullable = false, updatable = false)
    private UUID serviceId;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Column(name = "customer_id", nullable = false, updatable = false)
    private UUID customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ServiceCategory category;

    @Column(name = "service_title", nullable = false, length = 120)
    private String serviceTitle;

    @Column(name = "vehicle_title", length = 160)
    private String vehicleTitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_size", nullable = false, length = 10)
    private VehicleSize vehicleSize;

    /** The size (and so the price) is the one the customer chose by hand; the partner confirms it (audit S5). */
    @Column(name = "size_declared", nullable = false)
    private boolean sizeDeclaredByCustomer;

    @Column(name = "garage_car_id")
    private UUID garageCarId;

    @Column(name = "listing_id")
    private UUID listingId;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "mobile", nullable = false)
    private boolean mobile;

    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "wrap_color", length = 60)
    private String wrapColor;

    @Column(name = "wrap_finish", length = 10)
    private String wrapFinish;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "surcharge", nullable = false, precision = 12, scale = 2)
    private BigDecimal surcharge;

    @Column(name = "discount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discount;

    @Column(name = "discount_reason", length = 10)
    private String discountReason;

    @Column(name = "total", nullable = false, precision = 12, scale = 2)
    private BigDecimal total;

    @Column(name = "commission_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionPct;

    @Column(name = "commission_gross", nullable = false, precision = 12, scale = 2)
    private BigDecimal commissionGross;

    @Column(name = "commission", nullable = false, precision = 12, scale = 2)
    private BigDecimal commission;

    @Column(name = "partner_payout", nullable = false, precision = 12, scale = 2)
    private BigDecimal partnerPayout;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "hold_until")
    private Instant holdUntil;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "purchase_id")
    private UUID purchaseId;

    @Column(name = "kit_id")
    private UUID kitId;

    @Column(name = "quote_id")
    private UUID quoteId;

    @Column(name = "with_products", nullable = false)
    private boolean withProducts;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "refund_requested", nullable = false)
    private boolean refundRequested;

    /** What was asked back from the charge when a paid booking was cancelled; null when nothing was refunded. */
    @Column(name = "refund_amount", precision = 12, scale = 2)
    private BigDecimal refundAmount;

    /** Withheld from the refund: the pack discount the rest of the purchase lost with this cancellation (audit S6). */
    @Column(name = "pack_discount_lost", nullable = false, precision = 12, scale = 2)
    private BigDecimal packDiscountLost = BigDecimal.ZERO.setScale(2);

    @Column(name = "rating")
    private Integer rating;

    @Column(name = "rating_comment", length = 500)
    private String ratingComment;

    @Column(name = "rated_at")
    private Instant ratedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /** Who, what, when and for which vehicle. */
    public record Terms(UUID customerId, CarService service, VehicleSize size, String vehicleTitle, UUID garageCarId,
                        UUID listingId, Instant startsAt, Instant endsAt, boolean mobile, String address,
                        String wrapColor, String wrapFinish) {
    }

    /** Link to a purchase (pack, product with installation) or to an accepted quote; all may be null. */
    public record Origin(UUID purchaseId, UUID kitId, UUID quoteId, boolean withProducts) {

        public static final Origin DIRECT = new Origin(null, null, null, false);
    }

    protected ServiceBooking() {
    }

    public static ServiceBooking hold(Terms terms, PriceBreakdown amounts, Origin origin, Instant holdUntil) {
        Objects.requireNonNull(terms.service());
        if (terms.size() == null || terms.startsAt() == null || terms.endsAt() == null
                || !terms.endsAt().isAfter(terms.startsAt())) {
            throw new IllegalArgumentException("terms");
        }
        if (terms.mobile() && (terms.address() == null || terms.address().isBlank())) {
            throw new IllegalArgumentException("address");
        }
        ServiceBooking booking = new ServiceBooking();
        booking.id = UUID.randomUUID();
        booking.code = newCode("SV");
        booking.serviceId = terms.service().getId();
        booking.partnerId = terms.service().getPartnerId();
        booking.customerId = Objects.requireNonNull(terms.customerId());
        booking.category = terms.service().getCategory();
        booking.serviceTitle = terms.service().getTitle();
        booking.vehicleTitle = CarService.text(terms.vehicleTitle(), 160);
        booking.vehicleSize = terms.size();
        booking.garageCarId = terms.garageCarId();
        booking.listingId = terms.listingId();
        booking.startsAt = terms.startsAt();
        booking.endsAt = terms.endsAt();
        booking.mobile = terms.mobile();
        booking.address = terms.mobile() ? CarService.text(terms.address(), 300) : null;
        booking.wrapColor = CarService.text(terms.wrapColor(), 60);
        booking.wrapFinish = terms.wrapFinish();
        booking.price = amounts.price();
        booking.surcharge = amounts.surcharge();
        booking.discount = amounts.discount();
        booking.discountReason = amounts.discountReason();
        booking.total = amounts.total();
        booking.commissionPct = amounts.commissionPct();
        booking.commissionGross = amounts.commissionGross();
        booking.commission = amounts.commission();
        booking.partnerPayout = amounts.partnerPayout();
        booking.currency = "CRC";
        booking.status = BookingStatus.PENDING_PAYMENT;
        booking.holdUntil = holdUntil;
        Origin from = origin == null ? Origin.DIRECT : origin;
        booking.purchaseId = from.purchaseId();
        booking.kitId = from.kitId();
        booking.quoteId = from.quoteId();
        booking.withProducts = from.withProducts();
        booking.refundRequested = false;
        return booking;
    }

    public void attachCharge(UUID chargeId, Instant holdUntil) {
        this.chargeId = chargeId;
        if (holdUntil != null) {
            this.holdUntil = holdUntil;
        }
    }

    /** The reference the charge pays: the purchase, or the booking alone. */
    public UUID chargeReference() {
        return purchaseId != null ? purchaseId : id;
    }

    public void markPaid(Instant now) {
        ensure(status == BookingStatus.PENDING_PAYMENT, "mark paid");
        this.status = BookingStatus.CONFIRMED;
        this.paidAt = now;
        this.holdUntil = null;
    }

    /** @return true when it was waiting for the payment and now expired */
    public boolean expire(Instant now) {
        if (status != BookingStatus.PENDING_PAYMENT) {
            return false;
        }
        this.status = BookingStatus.EXPIRED;
        this.cancelledAt = now;
        this.holdUntil = null;
        return true;
    }

    /**
     * The customer cancels: a pending booking is released; a confirmed one only until {@code minNotice} before it
     * starts, with a refund of what was paid.
     */
    public void cancelByCustomer(String reason, Instant now, java.time.Duration minNotice) {
        cancelByCustomer(reason, now, minNotice, BigDecimal.ZERO);
    }

    /**
     * @param packDiscountLost pack discount the rest of the purchase loses with this cancellation: it is withheld from
     *                         the refund, at most the whole of it (the refund is never negative). Ignored for a
     *                         booking that was not paid.
     */
    public void cancelByCustomer(String reason, Instant now, java.time.Duration minNotice,
                                 BigDecimal packDiscountLost) {
        if (status == BookingStatus.CONFIRMED) {
            if (now.plus(minNotice).isAfter(startsAt)) {
                throw new IllegalArgumentException("tooLate");
            }
            BigDecimal lost = packDiscountLost == null || packDiscountLost.signum() < 0 ? BigDecimal.ZERO
                    : packDiscountLost.min(total);
            if (chargeId != null && total.signum() > 0) {
                this.packDiscountLost = lost.setScale(2, java.math.RoundingMode.HALF_UP);
                this.refundAmount = total.subtract(this.packDiscountLost);
                this.refundRequested = this.refundAmount.signum() > 0;
            }
        } else {
            ensure(status == BookingStatus.PENDING_PAYMENT, "cancel");
        }
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancelReason = CarService.text(reason, 300);
        this.holdUntil = null;
    }

    /**
     * Forfeits (part of) the pack discount of this paid booking because the pack is no longer complete: the customer
     * paid the difference through the smaller refund of the booking they cancelled, so this one now costs up to its
     * full price and Motoria no longer absorbs that part from its commission. The partner's payout does not change.
     *
     * @param upTo the most to forfeit
     * @return what was forfeited (zero when the booking has no pack discount)
     */
    public BigDecimal forfeitPackDiscount(BigDecimal upTo) {
        if (!holdsPackDiscount() || upTo == null || upTo.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal part = discount.min(upTo).setScale(2, java.math.RoundingMode.HALF_UP);
        this.discount = discount.subtract(part);
        this.total = total.add(part);
        this.commission = commission.add(part);
        if (discount.signum() == 0) {
            this.discountReason = null;
        }
        return part;
    }

    /** A paid booking (confirmed, done or missed) that still carries the discount of its pack. */
    public boolean holdsPackDiscount() {
        return kitId != null && "PACK".equals(discountReason) && discount.signum() > 0
                && (status == BookingStatus.CONFIRMED || status == BookingStatus.COMPLETED
                || status == BookingStatus.NO_SHOW);
    }

    public void markSizeDeclaredByCustomer() {
        this.sizeDeclaredByCustomer = true;
    }

    /**
     * The partner finished the service. Not before the appointment starts: a booking still to come cannot be closed
     * (it would stop being cancellable and refundable, and could be rated without the service).
     *
     * @throws IllegalArgumentException "notStarted" before {@code startsAt}
     */
    public void complete(Instant now) {
        ensure(status == BookingStatus.CONFIRMED, "complete");
        if (now.isBefore(startsAt)) {
            throw new IllegalArgumentException("notStarted");
        }
        this.status = BookingStatus.COMPLETED;
        this.completedAt = now;
    }

    public void markNoShow(Instant now) {
        ensure(status == BookingStatus.CONFIRMED && !now.isBefore(startsAt), "mark no-show");
        this.status = BookingStatus.NO_SHOW;
    }

    public void rate(int stars, String comment, Instant now) {
        ensure(status == BookingStatus.COMPLETED && rating == null, "rate");
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("rating");
        }
        this.rating = stars;
        this.ratingComment = CarService.text(comment, 500);
        this.ratedAt = now;
    }

    /** Holds a slot of the partner: paid, or waiting for the payment within its hold. */
    public boolean holdsSlot(Instant now) {
        return status == BookingStatus.CONFIRMED
                || status == BookingStatus.PENDING_PAYMENT && holdUntil != null && holdUntil.isAfter(now);
    }

    public boolean isOwnedBy(UUID userId) {
        return customerId.equals(userId);
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " a booking in status " + status);
        }
    }

    public static String newCode(String prefix) {
        StringBuilder code = new StringBuilder(prefix).append('-');
        for (int index = 0; index < 6; index++) {
            code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public ServiceCategory getCategory() {
        return category;
    }

    public String getServiceTitle() {
        return serviceTitle;
    }

    public String getVehicleTitle() {
        return vehicleTitle;
    }

    public VehicleSize getVehicleSize() {
        return vehicleSize;
    }

    public UUID getGarageCarId() {
        return garageCarId;
    }

    public UUID getListingId() {
        return listingId;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public boolean isMobile() {
        return mobile;
    }

    public String getAddress() {
        return address;
    }

    public String getWrapColor() {
        return wrapColor;
    }

    public String getWrapFinish() {
        return wrapFinish;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public BigDecimal getSurcharge() {
        return surcharge;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public String getDiscountReason() {
        return discountReason;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public BigDecimal getCommissionPct() {
        return commissionPct;
    }

    public BigDecimal getCommissionGross() {
        return commissionGross;
    }

    public BigDecimal getCommission() {
        return commission;
    }

    public BigDecimal getPartnerPayout() {
        return partnerPayout;
    }

    public String getCurrency() {
        return currency;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public Instant getHoldUntil() {
        return holdUntil;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public UUID getPurchaseId() {
        return purchaseId;
    }

    public UUID getKitId() {
        return kitId;
    }

    public UUID getQuoteId() {
        return quoteId;
    }

    public boolean isWithProducts() {
        return withProducts;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelReason() {
        return cancelReason;
    }

    public boolean isRefundRequested() {
        return refundRequested;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public BigDecimal getPackDiscountLost() {
        return packDiscountLost == null ? BigDecimal.ZERO.setScale(2) : packDiscountLost;
    }

    public boolean isSizeDeclaredByCustomer() {
        return sizeDeclaredByCustomer;
    }

    public Integer getRating() {
        return rating;
    }

    public String getRatingComment() {
        return ratingComment;
    }

    public Instant getRatedAt() {
        return ratedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
