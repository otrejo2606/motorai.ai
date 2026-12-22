package ai.motoria.carservice.service;

import ai.motoria.carservice.repository.ServiceBookingRepository;
import ai.motoria.common.port.ServiceBookingLoadPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implementation of {@link ServiceBookingLoadPort} (add-servicios-carro): joins the caller's transaction, so a booking
 * flushed in the same purchase is already counted.
 */
@ApplicationScoped
public class ServiceBookingLoadPortAdapter implements ServiceBookingLoadPort {

    @Inject
    ServiceBookingRepository bookings;

    @Override
    public List<Interval> activeIntervals(UUID partnerId, Instant from, Instant to) {
        return bookings.activeOverlapping(partnerId, from, to, Instant.now()).stream()
                .map(booking -> new Interval(booking.getStartsAt(), booking.getEndsAt())).toList();
    }
}
