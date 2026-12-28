package ai.motoria.common.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Implemented by {@code carservice} (add-servicios-carro): the service bookings that hold a bay of a partner (paid, or
 * waiting for payment within their hold), so the partner's availability counts them together with its inspection
 * sessions. A booking holds the bay from its start to its end (start plus the duration of the service), not only the
 * slot where it starts.
 */
public interface ServiceBookingLoadPort {

    /** Active bookings of the partner that overlap {@code [from, to)}. */
    List<Interval> activeIntervals(UUID partnerId, Instant from, Instant to);

    record Interval(Instant startsAt, Instant endsAt) {
    }
}
