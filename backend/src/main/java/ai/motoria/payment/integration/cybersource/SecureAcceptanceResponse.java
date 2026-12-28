package ai.motoria.payment.integration.cybersource;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A Secure Acceptance response (merchant POST notification, receipt or cancel page): form-urlencoded fields signed by
 * CyberSource. Only fields listed in {@code signed_field_names} are read, as the guide asks («Secure Acceptance
 * Hosted Checkout Integration Transaction Flow»: ignore any response field that is not signed).
 */
public final class SecureAcceptanceResponse {

    private final Map<String, String> fields;
    private final Set<String> signed;

    private SecureAcceptanceResponse(Map<String, String> fields) {
        this.fields = fields;
        String names = fields.getOrDefault("signed_field_names", "");
        this.signed = Arrays.stream(names.split(",")).map(String::trim).filter(name -> !name.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Parses an {@code application/x-www-form-urlencoded} body. A repeated field makes the body invalid (it could be
     * used to sign one value and read another).
     *
     * @throws IllegalArgumentException if the body cannot be read
     */
    public static SecureAcceptanceResponse parse(byte[] body) {
        Map<String, String> fields = new LinkedHashMap<>();
        String text = new String(body, StandardCharsets.UTF_8);
        for (String pair : text.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int equals = pair.indexOf('=');
            String name = URLDecoder.decode(equals < 0 ? pair : pair.substring(0, equals), StandardCharsets.UTF_8);
            String value = equals < 0 ? "" : URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8);
            if (fields.putIfAbsent(name, value) != null) {
                throw new IllegalArgumentException("Repeated field " + name);
            }
        }
        return new SecureAcceptanceResponse(fields);
    }

    /** Verifies the signature with the secret of the profile and access key the response names. */
    public boolean verify(CybersourceSettings settings) {
        return profile(settings).flatMap(profile -> profile.secretFor(fields.get("req_access_key")))
                .map(secret -> SecureAcceptanceSignature.verify(fields, secret)
                        && signed.contains("req_profile_id") && signed.contains("req_access_key"))
                .orElse(false);
    }

    /** The configured profile named by the (not yet verified) {@code req_profile_id}. */
    public Optional<CybersourceProfile> profile(CybersourceSettings settings) {
        return Optional.ofNullable(fields.get("req_profile_id")).flatMap(settings::bySecureAcceptanceProfile);
    }

    /** A signed field; empty when absent or not signed. Call only after {@link #verify}. */
    public Optional<String> signed(String name) {
        return signed.contains(name) ? Optional.ofNullable(fields.get(name)).filter(value -> !value.isBlank())
                : Optional.empty();
    }

    public Optional<CybersourceDecision> decision() {
        return signed("decision").flatMap(CybersourceDecision::of);
    }

    /** The charge: Motoria sends the charge id as {@code reference_number}. */
    public Optional<UUID> chargeId() {
        try {
            return signed("req_reference_number").map(UUID::fromString);
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
