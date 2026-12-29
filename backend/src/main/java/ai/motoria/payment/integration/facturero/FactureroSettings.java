package ai.motoria.payment.integration.facturero;

import ai.motoria.common.domain.ChargePurpose;
import org.eclipse.microprofile.config.Config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Configuration of the Facturero provider ({@code MOTORIA_FACTURERO_*}); the key and the secret have no default.
 *
 * @param purposes services charged through Facturero, whatever the general provider is; empty: none
 * @param unknown  configured purposes that do not exist or are not allowed here
 * @param cabys    13-digit CAByS code of the service, confirmed by Motoria's accountant
 */
public record FactureroSettings(String baseUrl, String apiKey, String webhookSecret, String cabys,
                                Set<ChargePurpose> purposes, List<String> unknown, List<String> foreignCurrencies,
                                Duration httpTimeout) {

    static final String PREFIX = "motoria.facturero.";
    static final String TEST_KEY = "test_";
    static final String LIVE_KEY = "fk_";
    /**
     * What Motoria may invoice as its own sale. Parts, notary fees, deposits and partner services are money of third
     * parties: a receipt in Motoria's name for the whole amount would be wrong.
     */
    static final Set<ChargePurpose> ALLOWED = Set.of(ChargePurpose.PROMOTION, ChargePurpose.LISTING_PUBLICATION);

    static FactureroSettings read(Config config) {
        Set<ChargePurpose> purposes = EnumSet.noneOf(ChargePurpose.class);
        List<String> unknown = new ArrayList<>();
        for (String entry : text(config, PREFIX + "purposes").split(",")) {
            String name = entry.trim().toUpperCase(Locale.ROOT);
            if (name.isEmpty()) {
                continue;
            }
            Optional<ChargePurpose> purpose = ALLOWED.stream().filter(value -> value.name().equals(name)).findFirst();
            purpose.ifPresentOrElse(purposes::add, () -> unknown.add(name));
        }
        List<String> foreign = new ArrayList<>();
        currency(config, purposes, ChargePurpose.PROMOTION, "motoria.promotion.currency", foreign);
        currency(config, purposes, ChargePurpose.LISTING_PUBLICATION, "motoria.publication.currency", foreign);
        return new FactureroSettings(text(config, PREFIX + "base-url").replaceAll("/+$", ""),
                text(config, PREFIX + "api-key"), text(config, PREFIX + "webhook-secret"),
                text(config, PREFIX + "cabys"), purposes, unknown, foreign,
                config.getOptionalValue(PREFIX + "http-timeout", Duration.class).orElse(Duration.ofSeconds(15)));
    }

    /** Problems that keep the provider from working; never includes a secret value. */
    List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (!baseUrl.startsWith("https://")) {
            problems.add("base-url must be an https URL");
        }
        if (!apiKey.startsWith(TEST_KEY) && !apiKey.startsWith(LIVE_KEY)) {
            problems.add("api-key must be a Facturero key (test_ or fk_)");
        }
        if (webhookSecret.length() < 20) {
            problems.add("webhook-secret is required");
        }
        if (!cabys.matches("[0-9]{13}")) {
            problems.add("cabys must have 13 digits");
        }
        if (!unknown.isEmpty()) {
            problems.add("purposes only accepts " + ALLOWED.stream().map(Enum::name).sorted().toList());
        }
        if (!foreignCurrencies.isEmpty()) {
            problems.add("only CRC is supported: check " + String.join(", ", foreignCurrencies));
        }
        return problems;
    }

    /** The test key works with Hacienda's staging and CyberSource's sandbox: no real money moves. */
    boolean live() {
        return apiKey.startsWith(LIVE_KEY);
    }

    private static void currency(Config config, Set<ChargePurpose> purposes, ChargePurpose purpose, String property,
                                 List<String> foreign) {
        String value = text(config, property);
        if (purposes.contains(purpose) && !value.isEmpty() && !"CRC".equalsIgnoreCase(value)) {
            foreign.add(property);
        }
    }

    private static String text(Config config, String name) {
        return config.getOptionalValue(name, String.class).map(String::trim).orElse("");
    }
}
