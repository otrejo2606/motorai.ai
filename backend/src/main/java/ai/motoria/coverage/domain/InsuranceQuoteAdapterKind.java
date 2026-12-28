package ai.motoria.coverage.domain;

import java.util.Locale;
import java.util.Optional;

/**
 * Who answers an online quote (design D14): the deterministic demo simulator, Broker Nexus through OmniaBrain, or the
 * backoffice by hand. {@code off} in the configuration turns the quoter off and the portal offers only the contact.
 */
public enum InsuranceQuoteAdapterKind {
    SIMULATOR,
    BROKERNEXUS,
    MANUAL;

    /** @return empty for "off", blank or an unknown value */
    public static Optional<InsuranceQuoteAdapterKind> parse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(valueOf(value.strip().toUpperCase(Locale.ROOT).replace("-", "").replace("_", "")));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }
}
