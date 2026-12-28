package ai.motoria.payment.integration.cybersource;

import org.eclipse.microprofile.config.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Configuration of the CyberSource provider, read only from the environment or a secret manager
 * ({@code MOTORIA_CYBERSOURCE_*}); nothing secret has a default. Profiles go in numbered slots
 * ({@code MOTORIA_CYBERSOURCE_P1_*} to {@code _P4_*}) whose content, logical id included, the owner chooses.
 *
 * @param environment     "test" or "production": selects the documented hosts unless overridden
 * @param checkoutUrl     Secure Acceptance "process transaction" endpoint (form POST)
 * @param restBaseUrl     REST API base URL
 * @param restAuth        "jwt" (recommended by CyberSource) or "http-signature" (deprecated March 2027)
 * @param receiptUrl      Motoria endpoint for the browser response (receipt and cancel); empty: profile setting
 * @param notificationUrl Motoria endpoint for the merchant POST notification; empty: profile setting
 */
public record CybersourceSettings(String environment, String checkoutUrl, String restBaseUrl, String restAuth,
                                  String receiptUrl, String notificationUrl, String localeEs, String localeEn,
                                  Duration httpTimeout, List<CybersourceProfile> profiles) {

    public static final String PREFIX = "motoria.cybersource.";
    public static final int SLOTS = 4;
    static final String TEST = "test";
    static final String PRODUCTION = "production";
    /** Documented in the Secure Acceptance Hosted Checkout guide, «Endpoints and Transaction Types». */
    static final String TEST_CHECKOUT = "https://testsecureacceptance.cybersource.com/pay";
    static final String PRODUCTION_CHECKOUT = "https://secureacceptance.cybersource.com/pay";
    /** Documented in the REST getting started guide and the Payments and Transaction Search guides. */
    static final String TEST_REST = "https://apitest.cybersource.com";
    static final String PRODUCTION_REST = "https://api.cybersource.com";

    public CybersourceSettings {
        profiles = List.copyOf(profiles);
    }

    /** Reads the settings; {@code portalBaseUrl} gives the default public URLs (the API is served under /api). */
    public static CybersourceSettings read(Config config, String portalBaseUrl) {
        String environment = text(config, "environment").orElse(TEST).toLowerCase(Locale.ROOT);
        boolean production = PRODUCTION.equals(environment);
        String base = portalBaseUrl == null ? "" : portalBaseUrl.replaceAll("/+$", "");
        List<CybersourceProfile> profiles = new ArrayList<>();
        for (int slot = 1; slot <= SLOTS; slot++) {
            String p = "p" + slot + ".";
            Optional<String> id = text(config, p + "id");
            if (id.isEmpty()) {
                continue;
            }
            profiles.add(new CybersourceProfile(id.get(), currencies(text(config, p + "currencies").orElse("")),
                    text(config, p + "merchant-id").orElse(null), text(config, p + "profile-id").orElse(null),
                    text(config, p + "access-key").orElse(null), text(config, p + "secret-key").orElse(null),
                    text(config, p + "previous-access-key").orElse(null),
                    text(config, p + "previous-secret-key").orElse(null),
                    text(config, p + "rest-key-id").orElse(null), text(config, p + "rest-secret-key").orElse(null),
                    !"false".equalsIgnoreCase(text(config, p + "new-charges").orElse("true"))));
        }
        return new CybersourceSettings(environment,
                text(config, "checkout-url").orElse(production ? PRODUCTION_CHECKOUT : TEST_CHECKOUT),
                text(config, "rest-base-url").orElse(production ? PRODUCTION_REST : TEST_REST),
                text(config, "rest-auth").orElse("jwt").toLowerCase(Locale.ROOT),
                text(config, "receipt-url").orElse(base.isEmpty() ? "" : base + "/api/payments/returns/cybersource"),
                text(config, "notification-url").orElse(base.isEmpty() ? "" : base
                        + "/api/payments/webhooks/cybersource"),
                text(config, "locale-es").orElse("es-mx"), text(config, "locale-en").orElse("en-us"),
                config.getOptionalValue(PREFIX + "http-timeout", Duration.class).orElse(Duration.ofSeconds(15)),
                profiles);
    }

    /** Problems that keep the provider from working; empty when it can be used. Never includes a secret value. */
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (!TEST.equals(environment) && !PRODUCTION.equals(environment)) {
            problems.add("environment must be test or production");
        }
        if (!"jwt".equals(restAuth) && !"http-signature".equals(restAuth)) {
            problems.add("rest-auth must be jwt or http-signature");
        }
        for (String url : List.of(checkoutUrl, restBaseUrl)) {
            if (!url.startsWith("https://")) {
                problems.add("checkout-url and rest-base-url must be https");
            }
        }
        for (String url : List.of(receiptUrl, notificationUrl)) {
            // CyberSource requires https with TLS 1.2+ for the receipt, cancel and merchant POST URLs.
            if (!url.isEmpty() && !url.startsWith("https://")) {
                problems.add("receipt-url and notification-url must be https");
            }
        }
        if (profiles.isEmpty()) {
            problems.add("at least one profile (MOTORIA_CYBERSOURCE_P1_*) is required");
        }
        Set<String> ids = new LinkedHashSet<>();
        for (CybersourceProfile profile : profiles) {
            profile.problem().ifPresent(problem -> problems.add("profile " + profile.logicalId() + ": " + problem));
            if (!ids.add(profile.logicalId())) {
                problems.add("profile ids must be unique: " + profile.logicalId());
            }
        }
        return problems.stream().distinct().toList();
    }

    /** The profile for a new charge: the first slot that takes new charges in that currency. */
    public Optional<CybersourceProfile> forNewCharge(String currency) {
        return profiles.stream().filter(CybersourceProfile::acceptsNewCharges)
                .filter(profile -> profile.accepts(currency)).findFirst();
    }

    public Optional<CybersourceProfile> byLogicalId(String logicalId) {
        return profiles.stream().filter(profile -> profile.logicalId().equals(logicalId)).findFirst();
    }

    /** The profile a Secure Acceptance response names (its {@code req_profile_id}). */
    public Optional<CybersourceProfile> bySecureAcceptanceProfile(String profileId) {
        return profiles.stream().filter(profile -> profile.profileId() != null && profile.profileId().equals(profileId))
                .findFirst();
    }

    public String locale(String language) {
        return "en".equals(language) ? localeEn : localeEs;
    }

    public boolean jwt() {
        return "jwt".equals(restAuth);
    }

    private static Optional<String> text(Config config, String name) {
        return config.getOptionalValue(PREFIX + name, String.class).map(String::trim).filter(value -> !value.isEmpty());
    }

    static Set<String> currencies(String csv) {
        Set<String> set = new LinkedHashSet<>();
        Arrays.stream(csv.split(",")).map(String::trim).filter(value -> !value.isEmpty())
                .map(value -> value.toUpperCase(Locale.ROOT)).forEach(set::add);
        return set;
    }
}
