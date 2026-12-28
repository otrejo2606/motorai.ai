package ai.motoria.omniabrain.domain;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-integracion-omniabrain D7: retries with growing wait, DEAD after the maximum, confirmation and manual events. */
class OutboundEventTest {

    private static final Duration BASE = Duration.ofSeconds(30);
    private static final Duration MAX = Duration.ofHours(6);
    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    private static OutboundEvent pending() {
        return OutboundEvent.create("usage.reported", 1, "usage:FEATURED:x", "x", "{}", "http", false, NOW);
    }

    @Test
    void backoffDoublesAndIsCapped() {
        assertEquals(Duration.ofSeconds(30), OutboundEvent.backoff(1, BASE, MAX));
        assertEquals(Duration.ofSeconds(60), OutboundEvent.backoff(2, BASE, MAX));
        assertEquals(Duration.ofSeconds(120), OutboundEvent.backoff(3, BASE, MAX));
        assertEquals(Duration.ofSeconds(240), OutboundEvent.backoff(4, BASE, MAX));
        assertEquals(MAX, OutboundEvent.backoff(15, BASE, MAX));
        assertEquals(MAX, OutboundEvent.backoff(64, BASE, MAX));
    }

    @Test
    void failuresAreRetriedLaterUntilTheyRunOutOfAttempts() {
        OutboundEvent event = pending();
        event.failed("HTTP 503", false, 3, BASE, MAX, NOW);
        assertEquals(OutboundStatus.FAILED, event.getStatus());
        assertEquals(NOW.plusSeconds(30), event.getNextAttemptAt());
        event.failed("HTTP 503", false, 3, BASE, MAX, NOW);
        assertEquals(NOW.plusSeconds(60), event.getNextAttemptAt());
        event.failed("HTTP 503", false, 3, BASE, MAX, NOW);
        assertEquals(OutboundStatus.DEAD, event.getStatus());
        assertEquals(3, event.getAttempts());
        assertFalse(event.getStatus().awaitsDispatch());
    }

    @Test
    void permanentRefusalIsDeadAtOnceAndAnOperatorCanRetryIt() {
        OutboundEvent event = pending();
        event.failed("HTTP 400", true, 8, BASE, MAX, NOW);
        assertEquals(OutboundStatus.DEAD, event.getStatus());
        event.retry(NOW);
        assertEquals(OutboundStatus.PENDING, event.getStatus());
        assertEquals(0, event.getAttempts());
    }

    @Test
    void deliveredWaitsForConfirmationUnlessAlreadyConfirmed() {
        OutboundEvent sent = pending();
        sent.delivered("OB-1", false, NOW);
        assertEquals(OutboundStatus.SENT, sent.getStatus());
        assertNotNull(sent.getSentAt());
        assertTrue(sent.confirm(NOW));
        assertFalse(sent.confirm(NOW), "a second confirmation changes nothing");
        assertEquals(OutboundStatus.CONFIRMED, sent.getStatus());

        OutboundEvent confirmed = pending();
        confirmed.delivered(null, true, NOW);
        assertEquals(OutboundStatus.CONFIRMED, confirmed.getStatus());
        assertThrows(IllegalStateException.class, () -> confirmed.delivered(null, true, NOW));
        assertThrows(IllegalStateException.class, () -> confirmed.retry(NOW));
    }

    @Test
    void manualEventsAreNeverDispatchedAndAreMarkedHandledByHand() {
        OutboundEvent manual = OutboundEvent.create("charge.requested", 1, "charge:1", "1", "{}", "manual", true, NOW);
        assertEquals(OutboundStatus.MANUAL, manual.getStatus());
        assertFalse(manual.getStatus().awaitsDispatch());
        manual.markHandled(NOW);
        assertEquals(OutboundStatus.CONFIRMED, manual.getStatus());
        assertThrows(IllegalStateException.class, () -> pending().markHandled(NOW));
    }
}
