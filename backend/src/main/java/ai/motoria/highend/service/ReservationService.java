package ai.motoria.highend.service;

import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.DependencyUnavailableException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ChargePort;
import ai.motoria.common.port.ChargeRequest;
import ai.motoria.common.port.ChargeSnapshot;
import ai.motoria.common.port.ListingSegmentPort;
import ai.motoria.highend.domain.ListingSegment;
import ai.motoria.highend.domain.Reservation;
import ai.motoria.highend.domain.ReservationStatus;
import ai.motoria.highend.domain.SegmentSettings;
import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.exception.HighEndErrorCodes;
import ai.motoria.highend.repository.ListingSegmentRepository;
import ai.motoria.highend.repository.ReservationRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * «Reservar con depósito» (add-gama-alta-coleccion). A verified buyer pays the configured deposit through the payment
 * module; once paid, the listing shows «Reservado» for the configured days. The backoffice then refunds the deposit
 * (the car did not match the specialist's report) or applies it to the purchase. Amount and days always come from
 * the server's rules, never from the client.
 */
@ApplicationScoped
public class ReservationService {

    @Inject
    ReservationRepository reservations;

    @Inject
    ListingSegmentRepository segments;

    @Inject
    SegmentService segmentService;

    @Inject
    ListingSegmentPort listings;

    @Inject
    ChargePort chargePort;

    @Inject
    BuyerGuard buyerGuard;

    @Inject
    HighEndNotifier notifier;

    /** After a reservation closed without payment the buyer waits this long before reserving again. */
    @ConfigProperty(name = "motoria.high-end.reservation.unpaid-cooldown", defaultValue = "PT6H")
    Duration unpaidCooldown = Duration.ofHours(6);

    @Transactional
    public HighEndViews.DepositCheckout reserve(UUID buyerId, UUID listingId) {
        ListingSegmentPort.Facts facts = listings.facts(listingId).orElseThrow(SegmentService::listingNotFound);
        if (!facts.published()) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_LISTING_NOT_PUBLISHED,
                    "Only a published listing can be reserved");
        }
        if (facts.sellerId().equals(buyerId)) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_OWN_LISTING, "You cannot reserve your own listing");
        }
        ListingSegment segment = segments.findForUpdate(listingId).filter(ListingSegment::isCollection)
                .orElseThrow(() -> new BusinessRuleException(HighEndErrorCodes.HIGH_END_NOT_COLLECTION,
                        "Only an approved collection listing takes a deposit"));
        buyerGuard.requireVerified(buyerId);
        if (!chargePort.available()) {
            throw new DependencyUnavailableException(HighEndErrorCodes.HIGH_END_PAYMENTS_UNAVAILABLE,
                    "Online payments are not available now");
        }
        Instant now = Instant.now();
        if (reservations.holding(segment.getListingId()).filter(found -> found.reservesOn(now)).isPresent()) {
            throw new InvalidStateException(HighEndErrorCodes.HIGH_END_ALREADY_RESERVED,
                    "The vehicle is already reserved");
        }
        // One reservation waiting for its payment per buyer: a pending one does not block the listing for others, so
        // the limit keeps a buyer from opening checkouts on many listings at once.
        for (Reservation pending : reservations.pendingOf(buyerId)) {
            if (pending.getListingId().equals(listingId)) {
                // The same buyer comes back to pay: the same checkout.
                ChargeSnapshot charge = pending.getChargeId() == null ? null
                        : chargePort.find(pending.getChargeId()).orElse(null);
                if (charge != null && "PENDING".equals(charge.status())) {
                    return checkout(pending, charge);
                }
            }
            throw new InvalidStateException(HighEndErrorCodes.HIGH_END_PENDING_RESERVATION,
                    "You already have a reservation waiting for its payment");
        }
        if (reservations.unpaidSince(buyerId, now.minus(unpaidCooldown)) > 0) {
            throw new BusinessRuleException(HighEndErrorCodes.HIGH_END_RESERVATION_COOLDOWN,
                    "A reservation of yours closed without payment; try again later",
                    List.of(String.valueOf(Math.max(unpaidCooldown.toHours(), 1))));
        }
        SegmentSettings settings = segmentService.settings();
        SegmentSettings.Deposit deposit = settings.depositFor(facts.currency());
        Reservation reservation = Reservation.open(listingId, buyerId, facts.sellerId(), deposit.amount(),
                deposit.currency(), settings.getReservationDays());
        reservations.persistAndFlush(reservation);
        ChargeSnapshot charge = chargePort.open(new ChargeRequest(ChargePurpose.COLLECTION_DEPOSIT,
                reservation.getId(), buyerId, reservation.getAmount(), reservation.getCurrency(),
                "Depósito de reserva " + (facts.publicCode() == null ? "" : facts.publicCode()).strip()));
        reservation.attachCharge(charge.id());
        Log.infov("high_end.deposit.opened reservation={0} listing={1}", reservation.getId(), listingId);
        return checkout(reservation, charge);
    }

    /** Payment confirmed: the listing is reserved. False (the payment module refunds) when it no longer waits. */
    @Transactional
    public boolean onPaid(UUID reservationId, UUID chargeId) {
        Optional<Reservation> found = reservations.findForUpdate(reservationId);
        if (found.isEmpty()) {
            return false;
        }
        Reservation reservation = found.get();
        // The listing's segment is the lock every deposit of the listing takes: two deposits paid at once are decided
        // one after the other and only the first one reserves (unique index of V104 on the ACTIVE one).
        segments.findForUpdate(reservation.getListingId());
        Instant now = Instant.now();
        boolean taken = reservations.list("listingId = ?1 and status = ?2 and id <> ?3", reservation.getListingId(),
                ReservationStatus.ACTIVE, reservation.getId()).stream().anyMatch(other -> other.reservesOn(now));
        if (taken) {
            reservation.cancelOutbid(now);
            return false;
        }
        boolean paid = reservation.markPaid(chargeId, now);
        if (paid) {
            Log.infov("high_end.deposit.paid reservation={0} listing={1}", reservationId, reservation.getListingId());
            notifier.depositPaid(reservation, listings.facts(reservation.getListingId()));
        }
        return paid;
    }

    @Transactional
    public void onUnpaid(UUID reservationId) {
        reservations.findForUpdate(reservationId).ifPresent(Reservation::cancelUnpaid);
    }

    /** Ends the reservations whose days passed: the listing is free again; the deposit waits for a decision. */
    @Transactional
    public int expireDue() {
        Instant now = Instant.now();
        int expired = 0;
        for (UUID id : reservations.dueToExpire(now, 100)) {
            Optional<Reservation> reservation = reservations.findForUpdate(id);
            if (reservation.isPresent() && reservation.get().expireIfDue(now)) {
                expired++;
            }
        }
        return expired;
    }

    @Transactional
    public List<HighEndViews.Reservation> mine(UUID buyerId) {
        return reservations.mine(buyerId).stream().map(this::toView).toList();
    }

    // ---------- Backoffice ----------

    @Transactional
    public PageResponse<HighEndViews.Reservation> search(ReservationStatus status, int page, int size) {
        PanacheQuery<Reservation> query = reservations.search(status, page, size);
        return new PageResponse<>(query.list().stream().map(this::toView).toList(), page, size, query.count());
    }

    /** Refunds the deposit through the payment module (it retries until the provider accepts). */
    @Transactional
    public HighEndViews.Reservation refund(UUID reservationId, String reason, String subject) {
        Reservation reservation = decidable(reservationId);
        reservation.refund(reason, subject, Instant.now());
        chargePort.refundPaid(reservation.getChargeId(), "Depósito de colección devuelto: " + reason.strip());
        Log.infov("high_end.deposit.refunded reservation={0} by={1}", reservationId, subject);
        notifier.depositDecided(reservation, true, listings.facts(reservation.getListingId()));
        return toView(reservation);
    }

    @Transactional
    public HighEndViews.Reservation apply(UUID reservationId, String reason, String subject) {
        Reservation reservation = decidable(reservationId);
        reservation.apply(reason, subject, Instant.now());
        Log.infov("high_end.deposit.applied reservation={0} by={1}", reservationId, subject);
        notifier.depositDecided(reservation, false, listings.facts(reservation.getListingId()));
        return toView(reservation);
    }

    Reservation decidable(UUID reservationId) {
        Reservation reservation = reservations.findForUpdate(reservationId).orElseThrow(() ->
                new NotFoundException(HighEndErrorCodes.HIGH_END_NOT_FOUND, "Reservation not found"));
        if (!reservation.getStatus().awaitsDecision() || reservation.getChargeId() == null) {
            throw new InvalidStateException(HighEndErrorCodes.HIGH_END_DEPOSIT_NOT_DECIDABLE,
                    "The deposit is not waiting for a decision");
        }
        return reservation;
    }

    HighEndViews.DepositCheckout checkout(Reservation reservation, ChargeSnapshot charge) {
        return new HighEndViews.DepositCheckout(reservation.getId(), charge.id(), charge.checkoutUrl(),
                reservation.getAmount(), reservation.getCurrency(), reservation.getReservationDays());
    }

    HighEndViews.Reservation toView(Reservation reservation) {
        Optional<ListingSegmentPort.Facts> facts = listings.facts(reservation.getListingId());
        return new HighEndViews.Reservation(reservation.getId(), reservation.getListingId(),
                facts.map(ListingSegmentPort.Facts::displayName).orElse(null),
                facts.map(ListingSegmentPort.Facts::publicCode).orElse(null), reservation.getBuyerId(),
                reservation.getAmount(), reservation.getCurrency(), reservation.getStatus(), reservation.getChargeId(),
                reservation.getPaidAt(), reservation.getReservedUntil(), reservation.getDecisionReason(),
                reservation.getDecidedBy(), reservation.getDecidedAt(), reservation.getCreatedAt());
    }
}
