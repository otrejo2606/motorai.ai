package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.listing.exception.ListingErrorCodes;
import io.quarkus.logging.Log;
import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * One-click links of the availability e-mail (add-captacion-mercado D1): {@code listingId.action.expiry.signature},
 * HMAC-SHA256 with a secret from the environment. Without a secret a random one is used per process (links from a
 * previous run stop working, which only means the seller uses "Mis anuncios").
 */
@ApplicationScoped
public class AvailabilityTokens {

    public enum Action {
        CONFIRM,
        SOLD
    }

    public record Claims(UUID listingId, Action action, Instant expiresAt) {
    }

    @ConfigProperty(name = "motoria.listing.availability.secret")
    Optional<String> secret;

    @ConfigProperty(name = "motoria.listing.availability.link-validity", defaultValue = "P21D")
    Duration validity;

    private byte[] key;

    @PostConstruct
    void init() {
        String configured = secret.filter(value -> value.length() >= 32).orElse(null);
        if (configured != null) {
            key = configured.getBytes(StandardCharsets.UTF_8);
        } else {
            Log.warn("motoria.listing.availability.secret is missing or shorter than 32 characters; using a random key");
            key = new byte[32];
            new SecureRandom().nextBytes(key);
        }
    }

    public String issue(UUID listingId, Action action, Instant now) {
        String payload = listingId + "." + action.name() + "." + now.plus(validity).getEpochSecond();
        return payload + "." + sign(payload);
    }

    public Claims verify(String token, Instant now) {
        String[] parts = token == null ? new String[0] : token.split("\\.");
        if (parts.length != 4) {
            throw invalid();
        }
        String payload = parts[0] + "." + parts[1] + "." + parts[2];
        if (!MessageDigest.isEqual(sign(payload).getBytes(StandardCharsets.US_ASCII),
                parts[3].getBytes(StandardCharsets.US_ASCII))) {
            throw invalid();
        }
        try {
            Instant expiresAt = Instant.ofEpochSecond(Long.parseLong(parts[2]));
            if (!expiresAt.isAfter(now)) {
                throw new BusinessRuleException(ListingErrorCodes.AVAILABILITY_TOKEN_EXPIRED, "The link expired");
            }
            return new Claims(UUID.fromString(parts[0]), Action.valueOf(parts[1]), expiresAt);
        } catch (IllegalArgumentException exception) {
            throw invalid();
        }
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot sign", exception);
        }
    }

    private static BusinessRuleException invalid() {
        return new BusinessRuleException(ListingErrorCodes.AVAILABILITY_TOKEN_INVALID, "The link is not valid");
    }
}
