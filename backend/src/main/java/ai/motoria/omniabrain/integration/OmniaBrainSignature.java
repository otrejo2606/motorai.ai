package ai.motoria.omniabrain.integration;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;

/**
 * HMAC-SHA256 signature of the integration, both ways (design D7). The signed text is
 * {@code <timestamp>.<raw body>} with the timestamp in epoch seconds, sent in its own header; the signature header
 * carries {@code sha256=<hex>}. The time window rejects replays of an old, validly signed request. Provisional until
 * OmniaBrain documents its own scheme (gate 0.1): only this class changes then.
 */
public final class OmniaBrainSignature {

    public static final String PREFIX = "sha256=";

    public enum Failure { MISSING, STALE, INVALID, NOT_CONFIGURED }

    public static class SignatureException extends RuntimeException {
        private final Failure failure;

        public SignatureException(Failure failure) {
            super("Signature rejected: " + failure);
            this.failure = failure;
        }

        public Failure failure() {
            return failure;
        }
    }

    private OmniaBrainSignature() {
    }

    public static String sign(String secret, long timestampSeconds, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((timestampSeconds + ".").getBytes(StandardCharsets.US_ASCII));
            return PREFIX + HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC not available", exception);
        }
    }

    /**
     * Verifies signature and time window; compares in constant time.
     *
     * @throws SignatureException with the reason, nothing else is read before this passes
     */
    public static void verify(String secret, String signature, String timestamp, byte[] body, Instant now,
                              Duration tolerance) {
        if (secret == null || secret.isBlank()) {
            throw new SignatureException(Failure.NOT_CONFIGURED);
        }
        if (signature == null || signature.isBlank() || timestamp == null || timestamp.isBlank()) {
            throw new SignatureException(Failure.MISSING);
        }
        long seconds;
        try {
            seconds = Long.parseLong(timestamp.trim());
        } catch (NumberFormatException exception) {
            throw new SignatureException(Failure.MISSING);
        }
        if (Math.abs(now.getEpochSecond() - seconds) > tolerance.toSeconds()) {
            throw new SignatureException(Failure.STALE);
        }
        String provided = signature.trim().toLowerCase(Locale.ROOT);
        if (!provided.startsWith(PREFIX)) {
            provided = PREFIX + provided;
        }
        byte[] expected = sign(secret, seconds, body).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, provided.getBytes(StandardCharsets.US_ASCII))) {
            throw new SignatureException(Failure.INVALID);
        }
    }
}
