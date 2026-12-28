package ai.motoria.highend.domain;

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
import java.util.UUID;

/**
 * «Reservar con depósito» of a collection listing (add-gama-alta-coleccion). The buyer pays the deposit online through
 * the payment module; once paid the listing shows «Reservado» for the configured days. The deposit is refunded when
 * the car does not match the specialist's report, as the backoffice decides; otherwise it is applied to the purchase.
 */
@Entity
@Table(name = "reservation", schema = "highend")
public class Reservation extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "reservation_days", nullable = false)
    private int reservationDays;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReservationStatus status = ReservationStatus.PENDING_PAYMENT;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "reserved_until")
    private Instant reservedUntil;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "decided_by", length = 255)
    private String decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Reservation() {
    }

    public static Reservation open(UUID listingId, UUID buyerId, UUID sellerId, BigDecimal amount, String currency,
                                   int reservationDays) {
        Reservation reservation = new Reservation();
        reservation.id = UUID.randomUUID();
        reservation.listingId = listingId;
        reservation.buyerId = buyerId;
        reservation.sellerId = sellerId;
        reservation.amount = amount;
        reservation.currency = currency;
        reservation.reservationDays = reservationDays;
        return reservation;
    }

    public void attachCharge(UUID charge) {
        chargeId = charge;
    }

    /** The deposit was paid: the listing is reserved from now. False when it no longer waits for the payment. */
    public boolean markPaid(UUID charge, Instant now) {
        if (status != ReservationStatus.PENDING_PAYMENT) {
            return false;
        }
        chargeId = charge;
        status = ReservationStatus.ACTIVE;
        paidAt = now;
        reservedUntil = now.plus(Duration.ofDays(reservationDays));
        return true;
    }

    public void cancelUnpaid() {
        if (status == ReservationStatus.PENDING_PAYMENT) {
            status = ReservationStatus.CANCELLED;
        }
    }

    /**
     * The deposit was paid but another buyer's deposit reserved the listing first: cancelled (the payment module
     * refunds it). It records the payment, so it does not count as a reservation left unpaid (no cool-down).
     */
    public void cancelOutbid(Instant now) {
        if (status == ReservationStatus.PENDING_PAYMENT) {
            status = ReservationStatus.CANCELLED;
            paidAt = now;
        }
    }

    /** The reservation time passed: the listing is free again, the deposit waits for the backoffice's decision. */
    public boolean expireIfDue(Instant now) {
        if (status == ReservationStatus.ACTIVE && reservedUntil != null && !reservedUntil.isAfter(now)) {
            status = ReservationStatus.EXPIRED;
            return true;
        }
        return false;
    }

    /** The backoffice gives the deposit back (the car did not match the specialist's report, or another reason). */
    public void refund(String reason, String subject, Instant now) {
        decide(ReservationStatus.REFUNDED, reason, subject, now);
    }

    /** The backoffice applies the deposit to the purchase (or keeps it as the conditions say). */
    public void apply(String reason, String subject, Instant now) {
        decide(ReservationStatus.APPLIED, reason, subject, now);
    }

    private void decide(ReservationStatus result, String reason, String subject, Instant now) {
        if (!status.awaitsDecision()) {
            throw new IllegalStateException("The deposit is not waiting for a decision");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("The decision needs a reason");
        }
        status = result;
        decisionReason = reason.strip();
        decidedBy = subject;
        decidedAt = now;
    }

    /** Holds the listing now: paid and inside its days, or waiting for the payment. */
    public boolean reservesOn(Instant now) {
        return status == ReservationStatus.ACTIVE && reservedUntil != null && reservedUntil.isAfter(now);
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public int getReservationDays() {
        return reservationDays;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public Instant getReservedUntil() {
        return reservedUntil;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
