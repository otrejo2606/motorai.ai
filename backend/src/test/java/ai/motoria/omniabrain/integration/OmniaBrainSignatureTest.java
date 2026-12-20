package ai.motoria.omniabrain.integration;

import ai.motoria.omniabrain.integration.OmniaBrainSignature.Failure;
import ai.motoria.omniabrain.integration.OmniaBrainSignature.SignatureException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-integracion-omniabrain D7: HMAC-SHA256 over timestamp.body and a 5-minute window. */
class OmniaBrainSignatureTest {

    private static final String SECRET = "test-only-secret";
    private static final Duration WINDOW = Duration.ofMinutes(5);
    private static final byte[] BODY = "{\"eventId\":\"e1\"}".getBytes(StandardCharsets.UTF_8);

    @Test
    void validSignatureInsideTheWindowPasses() {
        Instant now = Instant.parse("2026-12-20T12:00:00Z");
        long ts = now.getEpochSecond() - 120;
        String signature = OmniaBrainSignature.sign(SECRET, ts, BODY);
        assertTrue(signature.startsWith("sha256="));
        assertDoesNotThrow(() -> OmniaBrainSignature.verify(SECRET, signature, Long.toString(ts), BODY, now, WINDOW));
        // without the prefix and in upper case it is the same signature
        String bare = signature.substring("sha256=".length()).toUpperCase();
        assertDoesNotThrow(() -> OmniaBrainSignature.verify(SECRET, bare, Long.toString(ts), BODY, now, WINDOW));
    }

    @Test
    void tamperedBodyWrongKeyOrOtherTimestampAreRejected() {
        Instant now = Instant.now();
        long ts = now.getEpochSecond();
        String signature = OmniaBrainSignature.sign(SECRET, ts, BODY);
        byte[] tampered = "{\"eventId\":\"e2\"}".getBytes(StandardCharsets.UTF_8);
        assertEquals(Failure.INVALID, assertThrows(SignatureException.class, () -> OmniaBrainSignature.verify(SECRET,
                signature, Long.toString(ts), tampered, now, WINDOW)).failure());
        assertEquals(Failure.INVALID, assertThrows(SignatureException.class, () -> OmniaBrainSignature.verify("other",
                signature, Long.toString(ts), BODY, now, WINDOW)).failure());
        // the timestamp is part of what is signed: moving it breaks the signature
        assertEquals(Failure.INVALID, assertThrows(SignatureException.class, () -> OmniaBrainSignature.verify(SECRET,
                signature, Long.toString(ts - 1), BODY, now, WINDOW)).failure());
    }

    @Test
    void oldOrFutureRequestsOutsideTheWindowAreStale() {
        Instant now = Instant.now();
        long old = now.getEpochSecond() - 301;
        assertEquals(Failure.STALE, assertThrows(SignatureException.class, () -> OmniaBrainSignature.verify(SECRET,
                OmniaBrainSignature.sign(SECRET, old, BODY), Long.toString(old), BODY, now, WINDOW)).failure());
        long future = now.getEpochSecond() + 301;
        assertEquals(Failure.STALE, assertThrows(SignatureException.class, () -> OmniaBrainSignature.verify(SECRET,
                OmniaBrainSignature.sign(SECRET, future, BODY), Long.toString(future), BODY, now, WINDOW)).failure());
    }

    @Test
    void missingHeadersOrKeyAreRejected() {
        Instant now = Instant.now();
        String ts = Long.toString(now.getEpochSecond());
        assertEquals(Failure.MISSING, assertThrows(SignatureException.class,
                () -> OmniaBrainSignature.verify(SECRET, null, ts, BODY, now, WINDOW)).failure());
        assertEquals(Failure.MISSING, assertThrows(SignatureException.class,
                () -> OmniaBrainSignature.verify(SECRET, "sha256=abc", "not-a-number", BODY, now, WINDOW)).failure());
        assertEquals(Failure.NOT_CONFIGURED, assertThrows(SignatureException.class,
                () -> OmniaBrainSignature.verify("", "sha256=abc", ts, BODY, now, WINDOW)).failure());
    }
}
