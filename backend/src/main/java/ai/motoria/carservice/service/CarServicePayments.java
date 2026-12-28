package ai.motoria.carservice.service;

import ai.motoria.carservice.domain.BookingStatus;
import ai.motoria.carservice.domain.ServiceBooking;
import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.common.domain.ChargePurpose;
import ai.motoria.common.port.PaidServicePort;
import ai.motoria.common.port.PartsForServicesPort;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * add-servicios-carro: the payment module tells the services module when the charge of a booking or of a purchase
 * (pack, product with its installation) is paid or closed without payment. A purchase is paid all or nothing: if a
 * booking or an order of it can no longer take the payment, nothing is confirmed and the payment module refunds the
 * whole charge.
 */
@ApplicationScoped
public class CarServicePayments implements PaidServicePort {

    @Inject
    ServiceBookingRepository bookings;

    @Inject
    PartsForServicesPort parts;

    @Inject
    BookingService bookingService;

    @Inject
    QuoteService quoteService;

    Supplier<Instant> clock = Instant::now;

    @Override
    public ChargePurpose purpose() {
        return ChargePurpose.CAR_SERVICE;
    }

    @Override
    @Transactional
    public boolean onPaid(UUID referenceId, UUID chargeId) {
        List<ServiceBooking> group = bookings.ofReferenceForUpdate(referenceId);
        if (group.isEmpty()) {
            return false;
        }
        Instant now = clock.get();
        boolean withProducts = group.stream().anyMatch(ServiceBooking::isWithProducts);
        boolean payable = group.stream().allMatch(booking -> chargeId.equals(booking.getChargeId())
                && booking.getStatus() == BookingStatus.PENDING_PAYMENT);
        if (payable && withProducts && !parts.paid(referenceId, chargeId)) {
            payable = false;
        }
        if (!payable) {
            release(group, chargeId, now);
            if (withProducts) {
                parts.unpaid(referenceId, chargeId);
            }
            Log.warnv("services.paid_refused reference={0}: a booking or an order of the purchase is closed",
                    referenceId);
            return false;
        }
        for (ServiceBooking booking : group) {
            booking.markPaid(now);
            bookingService.notifyCustomer(booking, "Reserva " + booking.getCode() + " confirmada",
                    booking.getServiceTitle() + " el " + BookingService.when(booking.getStartsAt())
                            + ". Queda en Mis servicios y en su Mi Garaje.");
            bookingService.notifyPartner(booking, "Nueva reserva pagada " + booking.getCode(),
                    booking.getServiceTitle() + " el " + BookingService.when(booking.getStartsAt()) + " · "
                            + booking.getVehicleTitle() + "." + (booking.isSizeDeclaredByCustomer()
                            ? " El tamaño del vehículo (" + booking.getVehicleSize().name() + ") lo declaró el"
                            + " cliente: confírmelo al recibir el carro." : ""));
            Log.infov("services.booking.paid booking={0}", booking.getId());
        }
        return true;
    }

    @Override
    @Transactional
    public void onUnpaid(UUID referenceId, UUID chargeId) {
        List<ServiceBooking> group = bookings.ofReferenceForUpdate(referenceId);
        release(group, chargeId, clock.get());
        if (group.stream().anyMatch(ServiceBooking::isWithProducts)) {
            parts.unpaid(referenceId, chargeId);
        }
    }

    /** Bookings whose payment hold ended without payment free their slot (the charge may still be refunded). */
    public int releaseExpiredHolds() {
        Instant now = clock.get();
        int count = 0;
        // One transaction per booking: one that fails (paid or cancelled at the same moment) is left for the next run
        // without undoing the rest of the batch.
        for (UUID id : expiredHoldIds(now)) {
            try {
                if (releaseExpiredHold(id, now)) {
                    count++;
                }
            } catch (RuntimeException exception) {
                Log.warnv("services.job.hold_release_failed booking={0} error={1}", id,
                        exception.getClass().getSimpleName());
            }
        }
        return count;
    }

    @Transactional
    List<UUID> expiredHoldIds(Instant now) {
        return bookings.pendingHeldBefore(now).stream().map(ServiceBooking::getId).toList();
    }

    /** @return true when the booking was waiting for its payment and was released now */
    @Transactional
    boolean releaseExpiredHold(UUID bookingId, Instant now) {
        ServiceBooking booking = bookings.findById(bookingId, LockModeType.PESSIMISTIC_WRITE);
        if (booking == null || booking.getHoldUntil() == null || !booking.getHoldUntil().isBefore(now)
                || !booking.expire(now)) {
            return false;
        }
        quoteService.bookingUnpaid(booking);
        return true;
    }

    private void release(List<ServiceBooking> group, UUID chargeId, Instant now) {
        for (ServiceBooking booking : group) {
            if (chargeId.equals(booking.getChargeId()) && booking.expire(now)) {
                quoteService.bookingUnpaid(booking);
            }
        }
    }
}
