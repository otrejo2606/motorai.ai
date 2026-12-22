package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code carservice} (add-servicios-carro): start times of the service bookings that hold a slot of a
 * partner (paid, or waiting for payment within their hold), so the partner's availability counts them together with
 * its inspection sessions.
 */
public interface ServiceBookingLoadPort {

    List<Instant> activeStarts(UUID partnerId, Instant from, Instant to);
}
