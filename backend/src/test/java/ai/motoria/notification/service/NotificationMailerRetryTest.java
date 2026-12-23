package ai.motoria.notification.service;

import io.smallrye.mutiny.Uni;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Audit finding 19: the e-mail of a notification is tried again when the send fails. */
class NotificationMailerRetryTest {

    private NotificationMailer mailer(int retries) {
        NotificationMailer mailer = new NotificationMailer();
        mailer.retries = retries;
        mailer.retryInitialWait = Duration.ofMillis(1);
        mailer.retryMaxWait = Duration.ofMillis(5);
        return mailer;
    }

    private static Uni<String> failingTimes(int failures, AtomicInteger attempts) {
        return Uni.createFrom().deferred(() -> attempts.incrementAndGet() <= failures
                ? Uni.createFrom().failure(new IllegalStateException("smtp down"))
                : Uni.createFrom().item("sent"));
    }

    @Test
    void aSendThatFailsTwiceIsDeliveredOnTheThirdAttempt() {
        AtomicInteger attempts = new AtomicInteger();

        String result = mailer(3).withRetries(failingTimes(2, attempts)).await().atMost(Duration.ofSeconds(5));

        assertEquals("sent", result);
        assertEquals(3, attempts.get());
    }

    @Test
    void theRetriesStopAtTheLimit() {
        AtomicInteger attempts = new AtomicInteger();

        assertThrows(IllegalStateException.class,
                () -> mailer(3).withRetries(failingTimes(10, attempts)).await().atMost(Duration.ofSeconds(5)));
        assertEquals(4, attempts.get(), "the first attempt and three more");
    }

    @Test
    void withoutRetriesTheSendIsTriedOnce() {
        AtomicInteger attempts = new AtomicInteger();

        assertThrows(IllegalStateException.class,
                () -> mailer(0).withRetries(failingTimes(10, attempts)).await().atMost(Duration.ofSeconds(5)));
        assertEquals(1, attempts.get());
    }
}
