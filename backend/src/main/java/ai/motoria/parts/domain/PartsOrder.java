package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * An order of a buyer to one store (add-marketplace-accesorios): several products, delivery, optional partner workshop
 * and preferred date, with the prices fixed when ordering. Paid online (Motoria collects as the merchant) or, when the
 * store allows it, at the store. The store confirms stock within a deadline or the order is cancelled and refunded;
 * once delivered the buyer has a return window for products not installed, and the order completes when it closes.
 * See {@link OrderStatus} for the transitions; an illegal one throws {@link IllegalStateException}.
 */
@Entity
@Table(name = "purchase_order", schema = "parts")
public class PartsOrder extends AuditableEntity {

    public static final String TIMEOUT_REASON = "STORE_TIMEOUT";
    private static final char[] CODE = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 12, updatable = false)
    private String code;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 10, updatable = false)
    private PaymentMode paymentMode;

    @Column(name = "charge_id")
    private UUID chargeId;

    /** add-accesorios-compatibles: the purchase grouping the orders of several stores paid with one charge. */
    @Column(name = "purchase_id", updatable = false)
    private UUID purchaseId;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery", nullable = false, length = 16, updatable = false)
    private DeliveryOption delivery;

    @Column(name = "workshop_id", updatable = false)
    private UUID workshopId;

    @Column(name = "workshop_name", length = 200, updatable = false)
    private String workshopName;

    @Column(name = "preferred_date", nullable = false, updatable = false)
    private LocalDate preferredDate;

    @Column(name = "products_total", nullable = false, precision = 14, scale = 0, updatable = false)
    private BigDecimal productsTotal;

    @Column(name = "services_total", nullable = false, precision = 14, scale = 0, updatable = false)
    private BigDecimal servicesTotal;

    @Column(name = "shipping_total", nullable = false, precision = 14, scale = 0, updatable = false)
    private BigDecimal shippingTotal;

    /** add-accesorios-compatibles: discount of the kits curated by Motoria (Motoria gives it from its commission). */
    @Column(name = "discount_total", nullable = false, precision = 14, scale = 0)
    private BigDecimal discountTotal = BigDecimal.ZERO;

    /** What the buyer pays for the order: it grows by the kit discount the order forfeits (audit S6). */
    @Column(name = "total", nullable = false, precision = 14, scale = 0)
    private BigDecimal total;

    /** What was asked back from the charge when a paid order was closed; null when nothing was refunded. */
    @Column(name = "refund_amount", precision = 14, scale = 0)
    private BigDecimal refundAmount;

    /** Withheld from the refund: the kit discount the rest of the purchase lost when the buyer gave this order up. */
    @Column(name = "pack_discount_lost", nullable = false, precision = 14, scale = 0)
    private BigDecimal packDiscountLost = BigDecimal.ZERO;

    /** Kit discount this order gave up because another part of its purchase was cancelled or returned. */
    @Column(name = "pack_discount_forfeited", nullable = false, precision = 14, scale = 0)
    private BigDecimal packDiscountForfeited = BigDecimal.ZERO;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "garage_car_id", updatable = false)
    private UUID garageCarId;

    @Column(name = "buyer_note", length = 500, updatable = false)
    private String buyerNote;

    @Column(name = "store_note", length = 500)
    private String storeNote;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "return_reason", length = 500)
    private String returnReason;

    @Column(name = "refund_requested", nullable = false)
    private boolean refundRequested;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "confirm_by")
    private Instant confirmBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "return_until")
    private Instant returnUntil;

    @Column(name = "return_requested_at")
    private Instant returnRequestedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** The store cancelled the order after confirming it (counted and shown to the backoffice). */
    @Column(name = "store_cancelled_at")
    private Instant storeCancelledAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "order_id", nullable = false, updatable = false)
    @OrderBy("position")
    private List<PartsOrderItem> items = new ArrayList<>();

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartsOrder() {
    }

    /** How the order is delivered and paid. */
    public record Terms(PaymentMode paymentMode, DeliveryOption delivery, UUID workshopId, String workshopName,
                        LocalDate preferredDate, BigDecimal shipping, UUID garageCarId, String note) {
    }

    public static PartsOrder place(UUID storeId, UUID buyerId, Terms terms, List<PartsOrderItem.Draft> drafts,
                                   Instant now, Duration confirmWindow) {
        if (drafts == null || drafts.isEmpty()) {
            throw new IllegalArgumentException("items");
        }
        if (terms.delivery() == null) {
            throw new IllegalArgumentException("delivery");
        }
        if (terms.delivery() == DeliveryOption.PARTNER_WORKSHOP && terms.workshopId() == null) {
            throw new IllegalArgumentException("workshop");
        }
        if (terms.preferredDate() == null) {
            throw new IllegalArgumentException("preferredDate");
        }
        PartsOrder order = new PartsOrder();
        order.id = UUID.randomUUID();
        order.code = newCode();
        order.storeId = Objects.requireNonNull(storeId);
        order.buyerId = Objects.requireNonNull(buyerId);
        order.paymentMode = Objects.requireNonNull(terms.paymentMode());
        order.delivery = terms.delivery();
        order.workshopId = terms.delivery() == DeliveryOption.PARTNER_WORKSHOP ? terms.workshopId() : null;
        order.workshopName = order.workshopId == null ? null : PartOffer.text(terms.workshopName(), 200);
        order.preferredDate = terms.preferredDate();
        order.garageCarId = terms.garageCarId();
        order.buyerNote = PartOffer.text(terms.note(), 500);
        order.currency = "CRC";
        for (int index = 0; index < drafts.size(); index++) {
            PartsOrderItem.Draft draft = drafts.get(index);
            if (draft.install() && terms.delivery() != DeliveryOption.STORE_INSTALL) {
                throw new IllegalArgumentException("install");
            }
            order.items.add(PartsOrderItem.of(draft, index));
        }
        order.productsTotal = order.items.stream().map(PartsOrderItem::getLineProducts)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        order.servicesTotal = order.items.stream().map(PartsOrderItem::getLineServices)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        order.shippingTotal = terms.delivery() == DeliveryOption.SHIPPING && terms.shipping() != null
                ? terms.shipping() : BigDecimal.ZERO;
        order.discountTotal = order.items.stream().map(PartsOrderItem::getDiscount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        order.total = order.productsTotal.add(order.servicesTotal).add(order.shippingTotal)
                .subtract(order.discountTotal);
        if (order.paymentMode == PaymentMode.ONLINE) {
            order.status = OrderStatus.PENDING_PAYMENT;
        } else {
            order.status = OrderStatus.RESERVED;
            order.confirmBy = now.plus(confirmWindow);
        }
        return order;
    }

    static String newCode() {
        StringBuilder code = new StringBuilder("PD-");
        for (int index = 0; index < 6; index++) {
            code.append(CODE[RANDOM.nextInt(CODE.length)]);
        }
        return code.toString();
    }

    /** Joins the order to a purchase of several stores, before its charge is opened. */
    public void joinPurchase(UUID purchase) {
        if (status != OrderStatus.PENDING_PAYMENT || chargeId != null || purchaseId != null) {
            throw new IllegalStateException("The order cannot join a purchase");
        }
        this.purchaseId = Objects.requireNonNull(purchase);
    }

    public UUID getPurchaseId() {
        return purchaseId;
    }

    public void attachCharge(UUID charge) {
        if (status != OrderStatus.PENDING_PAYMENT || chargeId != null) {
            throw new IllegalStateException("The order already has a charge");
        }
        this.chargeId = Objects.requireNonNull(charge);
    }

    /** The payment module reported the charge paid: the store now has the deadline to confirm stock. */
    public boolean markPaid(Instant now, Duration confirmWindow) {
        if (status != OrderStatus.PENDING_PAYMENT) {
            return false;
        }
        status = OrderStatus.PAID;
        paidAt = now;
        confirmBy = now.plus(confirmWindow);
        return true;
    }

    /** The charge expired or failed. */
    public boolean expire(Instant now) {
        if (status != OrderStatus.PENDING_PAYMENT) {
            return false;
        }
        status = OrderStatus.EXPIRED;
        closedAt = now;
        return true;
    }

    public void confirm(String note, Instant now) {
        require(status == OrderStatus.PAID || status == OrderStatus.RESERVED, "Only a paid or reserved order");
        status = OrderStatus.CONFIRMED;
        storeNote = PartOffer.text(note, 500);
        confirmedAt = now;
    }

    public void reject(String why, Instant now) {
        require(status == OrderStatus.PAID || status == OrderStatus.RESERVED, "Only a paid or reserved order");
        close(OrderStatus.REJECTED, requireReason(why), now);
    }

    /** The buyer cancels before the store confirms. */
    public void cancelByBuyer(String why, Instant now) {
        require(status == OrderStatus.PENDING_PAYMENT || status == OrderStatus.PAID
                || status == OrderStatus.RESERVED, "The store already confirmed the order");
        close(OrderStatus.CANCELLED, PartOffer.text(why, 500), now);
    }

    /**
     * The store cancels a confirmed order (for example the buyer never came). The reason is required and the
     * cancellation is recorded: a store that confirms and then cancels may be selling outside the platform.
     */
    public void cancelByStore(String why, Instant now) {
        require(status == OrderStatus.CONFIRMED, "Only a confirmed order");
        close(OrderStatus.CANCELLED, requireReason(why), now);
        storeCancelledAt = now;
    }

    /** The store did not confirm stock in time. */
    public boolean timeOut(Instant now) {
        if ((status != OrderStatus.PAID && status != OrderStatus.RESERVED) || confirmBy == null
                || now.isBefore(confirmBy)) {
            return false;
        }
        close(OrderStatus.CANCELLED, TIMEOUT_REASON, now);
        return true;
    }

    /** Handed over or installed: the return window starts. */
    public void deliver(String note, Instant now, Duration returnWindow) {
        require(status == OrderStatus.CONFIRMED, "Only a confirmed order");
        status = OrderStatus.DELIVERED;
        deliveredAt = now;
        returnUntil = now.plus(returnWindow);
        if (note != null && !note.isBlank()) {
            storeNote = PartOffer.text(note, 500);
        }
    }

    /** Returns only cover products not installed, within the window; installed ones follow their warranty. */
    public boolean returnable(Instant now) {
        return status == OrderStatus.DELIVERED && returnRequestedAt == null && returnUntil != null
                && now.isBefore(returnUntil) && items.stream().noneMatch(PartsOrderItem::isInstall);
    }

    public void requestReturn(String why, Instant now) {
        require(returnable(now), "The order cannot be returned");
        returnReason = requireReason(why);
        returnRequestedAt = now;
    }

    /** The store or the backoffice accepts (refund) or declines a return request. */
    public void resolveReturn(boolean accept, String note, Instant now) {
        require(status == OrderStatus.DELIVERED && returnRequestedAt != null, "No return was requested");
        if (accept) {
            close(OrderStatus.RETURNED, returnReason, now);
        } else {
            storeNote = PartOffer.text(note, 500);
            returnRequestedAt = null;
        }
    }

    /** The return window closed without an open return: the sale is final and enters the store's settlement. */
    public boolean complete(Instant now) {
        if (status != OrderStatus.DELIVERED || returnRequestedAt != null || returnUntil == null
                || now.isBefore(returnUntil)) {
            return false;
        }
        status = OrderStatus.COMPLETED;
        completedAt = now;
        return true;
    }

    /** The backoffice refunds a completed order (claim or warranty case). */
    public void refundCompleted(String why, Instant now) {
        require(status == OrderStatus.COMPLETED, "Only a completed order");
        close(OrderStatus.REFUNDED, requireReason(why), now);
    }

    private void close(OrderStatus to, String why, Instant now) {
        status = to;
        reason = why;
        closedAt = now;
        refundRequested = paymentMode == PaymentMode.ONLINE && paidAt != null;
        refundAmount = refundRequested ? total : null;
    }

    /**
     * The buyer gave up this paid order of a purchase (cancelled it or returned it) and the rest of the purchase loses
     * its kit discount for it (audit S6): that discount is withheld from the refund, at most the whole of it. Call it
     * right after the order was closed with a refund.
     *
     * @return what was withheld
     */
    public BigDecimal withholdPackDiscount(BigDecimal lost) {
        if (!refundRequested || refundAmount == null || lost == null || lost.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal withheld = lost.setScale(0, java.math.RoundingMode.DOWN).min(total);
        packDiscountLost = withheld;
        refundAmount = total.subtract(withheld);
        refundRequested = refundAmount.signum() > 0;
        return withheld;
    }

    /** A paid order still alive (not closed) that carries a kit discount. */
    public boolean holdsKitDiscount() {
        return isPaidOnline() && getDiscountTotal().signum() > 0 && (status == OrderStatus.PAID
                || status == OrderStatus.CONFIRMED || status == OrderStatus.DELIVERED
                || status == OrderStatus.COMPLETED);
    }

    /** The kits whose discount this order was bought with. */
    public java.util.Set<UUID> kitIds() {
        java.util.Set<UUID> ids = new java.util.LinkedHashSet<>();
        items.forEach(item -> {
            if (item.getKitId() != null) {
                ids.add(item.getKitId());
            }
        });
        return ids;
    }

    /** The discount of these kits the order still carries; zero when it no longer holds any. */
    public BigDecimal kitDiscountOf(java.util.Collection<UUID> kits) {
        if (!holdsKitDiscount() || kits == null) {
            return BigDecimal.ZERO;
        }
        return items.stream().filter(item -> item.getKitId() != null && kits.contains(item.getKitId()))
                .map(PartsOrderItem::getDiscount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Forfeits (part of) the discount of these kits because the kit is no longer complete: the buyer paid the
     * difference through the smaller refund of what they gave up, so the order now costs up to its full price. What
     * the store receives does not change (Motoria stops absorbing that part from its commission).
     *
     * @param upTo the most to forfeit, in whole colones
     * @return what was forfeited
     */
    public BigDecimal forfeitKitDiscount(java.util.Collection<UUID> kits, BigDecimal upTo) {
        if (!holdsKitDiscount() || kits == null || upTo == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal pending = upTo.setScale(0, java.math.RoundingMode.DOWN);
        BigDecimal forfeited = BigDecimal.ZERO;
        for (PartsOrderItem item : items) {
            if (pending.signum() <= 0) {
                break;
            }
            if (item.getKitId() != null && kits.contains(item.getKitId())) {
                BigDecimal part = item.forfeitDiscount(pending);
                pending = pending.subtract(part);
                forfeited = forfeited.add(part);
            }
        }
        discountTotal = getDiscountTotal().subtract(forfeited);
        total = total.add(forfeited);
        packDiscountForfeited = getPackDiscountForfeited().add(forfeited);
        return forfeited;
    }

    private static String requireReason(String why) {
        String clean = PartOffer.text(why, 500);
        if (clean == null || clean.length() < 5) {
            throw new IllegalArgumentException("reason");
        }
        return clean;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    public boolean isPaidOnline() {
        return paymentMode == PaymentMode.ONLINE && paidAt != null;
    }

    public int unitsOf(UUID offerId) {
        return items.stream().filter(item -> item.getOfferId().equals(offerId)).mapToInt(PartsOrderItem::getQuantity)
                .sum();
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public UUID getStoreId() {
        return storeId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public PaymentMode getPaymentMode() {
        return paymentMode;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public DeliveryOption getDelivery() {
        return delivery;
    }

    public UUID getWorkshopId() {
        return workshopId;
    }

    public String getWorkshopName() {
        return workshopName;
    }

    public LocalDate getPreferredDate() {
        return preferredDate;
    }

    public BigDecimal getProductsTotal() {
        return productsTotal;
    }

    public BigDecimal getServicesTotal() {
        return servicesTotal;
    }

    public BigDecimal getShippingTotal() {
        return shippingTotal;
    }

    public BigDecimal getDiscountTotal() {
        return discountTotal == null ? BigDecimal.ZERO : discountTotal;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public BigDecimal getPackDiscountLost() {
        return packDiscountLost == null ? BigDecimal.ZERO : packDiscountLost;
    }

    public BigDecimal getPackDiscountForfeited() {
        return packDiscountForfeited == null ? BigDecimal.ZERO : packDiscountForfeited;
    }

    public String getCurrency() {
        return currency;
    }

    public UUID getGarageCarId() {
        return garageCarId;
    }

    public String getBuyerNote() {
        return buyerNote;
    }

    public String getStoreNote() {
        return storeNote;
    }

    public String getReason() {
        return reason;
    }

    public String getReturnReason() {
        return returnReason;
    }

    public boolean isRefundRequested() {
        return refundRequested;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getConfirmBy() {
        return confirmBy;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Instant getReturnUntil() {
        return returnUntil;
    }

    public Instant getReturnRequestedAt() {
        return returnRequestedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getStoreCancelledAt() {
        return storeCancelledAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public List<PartsOrderItem> getItems() {
        return List.copyOf(items);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
