package ai.motoria.payment.integration.cybersource;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * One merchant account and Secure Acceptance profile, under a logical id chosen by the owner (for example "crc" or
 * "usd"). Several can be configured at once: one per currency, or the profile of a new acquirer next to the old one
 * while the old one still has payments that may need a refund ({@code acceptsNewCharges=false}). The logical id is
 * stored in each charge's provider reference, so changing acquirer never needs a code change.
 *
 * @param accessKey          Secure Acceptance access key (public, sent in the form)
 * @param secretKey          Secure Acceptance secret key (signs the form and verifies the responses)
 * @param previousAccessKey  access key being rotated out: responses signed with it are still accepted
 * @param restKeyId          REST shared secret key id
 * @param restSecretKey      REST shared secret (Base64, as the Business Center gives it)
 */
public record CybersourceProfile(String logicalId, Set<String> currencies, String merchantId, String profileId,
                                 String accessKey, String secretKey, String previousAccessKey,
                                 String previousSecretKey, String restKeyId, String restSecretKey,
                                 boolean acceptsNewCharges) {

    static final Pattern LOGICAL_ID = Pattern.compile("[a-z0-9-]{1,20}");

    public CybersourceProfile {
        Objects.requireNonNull(logicalId, "logicalId");
        logicalId = logicalId.trim().toLowerCase(Locale.ROOT);
        currencies = Set.copyOf(currencies);
    }

    /** Problems that keep the profile from working; empty when complete. Never includes a secret value. */
    public Optional<String> problem() {
        if (!LOGICAL_ID.matcher(logicalId).matches()) {
            return Optional.of("id must be 1-20 characters a-z, 0-9 or -");
        }
        if (currencies.isEmpty() || !Set.of("CRC", "USD").containsAll(currencies)) {
            return Optional.of("currencies must be CRC and/or USD");
        }
        if (blank(merchantId) || blank(profileId) || blank(accessKey) || blank(secretKey) || blank(restKeyId)
                || blank(restSecretKey)) {
            return Optional.of("merchant-id, profile-id, access-key, secret-key, rest-key-id and rest-secret-key are "
                    + "required");
        }
        if (blank(previousAccessKey) != blank(previousSecretKey)) {
            return Optional.of("previous-access-key and previous-secret-key go together");
        }
        return Optional.empty();
    }

    public boolean accepts(String currency) {
        return currency != null && currencies.contains(currency.toUpperCase(Locale.ROOT));
    }

    /** The Secure Acceptance secret key that signed a response, chosen by its access key (key rotation). */
    public Optional<String> secretFor(String responseAccessKey) {
        if (responseAccessKey == null) {
            return Optional.empty();
        }
        if (responseAccessKey.equals(accessKey)) {
            return Optional.of(secretKey);
        }
        if (!blank(previousAccessKey) && responseAccessKey.equals(previousAccessKey)) {
            return Optional.of(previousSecretKey);
        }
        return Optional.empty();
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    /** Never prints keys. */
    @Override
    public String toString() {
        return "CybersourceProfile[" + logicalId + " " + currencies + " merchant=" + merchantId + "]";
    }
}
