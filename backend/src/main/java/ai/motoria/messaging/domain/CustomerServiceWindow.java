package ai.motoria.messaging.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * WhatsApp customer service window: free-form messages are allowed only within 24 hours of the last message received
 * from the customer; outside it only approved templates may be sent.
 */
public final class CustomerServiceWindow {

    public static final Duration LENGTH = Duration.ofHours(24);

    private CustomerServiceWindow() {
    }

    public static boolean isOpen(Instant lastInboundAt, Instant now) {
        return lastInboundAt != null && !now.isBefore(lastInboundAt) && now.isBefore(lastInboundAt.plus(LENGTH));
    }

    /** When the window closes, or null when it is not open. */
    public static Instant closesAt(Instant lastInboundAt, Instant now) {
        return isOpen(lastInboundAt, now) ? lastInboundAt.plus(LENGTH) : null;
    }
}
