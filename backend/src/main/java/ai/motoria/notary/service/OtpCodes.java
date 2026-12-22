package ai.motoria.notary.service;

import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Six-digit one-time codes and their keyed hash (HMAC-SHA256 over the challenge id and the code), add-modulo-notarios
 * D2. The key comes from {@code motoria.notary.otp.hash-key} (base64, from the secrets manager); without it a random key
 * per process is used, which is enough for codes that live ten minutes on a single instance.
 */
@ApplicationScoped
public class OtpCodes {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final byte[] key;

    @Inject
    public OtpCodes(@ConfigProperty(name = "motoria.notary.otp.hash-key") Optional<String> base64Key) {
        this.key = base64Key.filter(value -> !value.isBlank())
                .map(value -> Base64.getDecoder().decode(value.trim()))
                .orElseGet(() -> {
                    Log.warn("notary.otp: no hash key configured; using a random key for this process");
                    byte[] random = new byte[32];
                    RANDOM.nextBytes(random);
                    return random;
                });
    }

    public String newCode() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    public String hash(UUID challengeId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            byte[] digest = mac.doFinal((challengeId + ":" + (code == null ? "" : code.trim()))
                    .getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
