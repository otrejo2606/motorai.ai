package ai.motoria.verification.service;

import ai.motoria.verification.domain.VerificationLevel;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

/**
 * Prices and limits of the verification orders (add-orden-verificacion, design D4). The price always comes from here,
 * never from the client; an empty price means that level is not offered.
 */
@ApplicationScoped
public class VerificationSettings {

    @ConfigProperty(name = "motoria.verification.price.basic")
    Optional<BigDecimal> basicPrice;

    @ConfigProperty(name = "motoria.verification.price.full")
    Optional<BigDecimal> fullPrice;

    @ConfigProperty(name = "motoria.verification.currency", defaultValue = "USD")
    String currency;

    @ConfigProperty(name = "motoria.verification.country", defaultValue = "CR")
    String country;

    @ConfigProperty(name = "motoria.verification.consent-version", defaultValue = "2026-12")
    String consentVersion;

    @ConfigProperty(name = "motoria.verification.report-link-validity", defaultValue = "P30D")
    Duration reportLinkValidity;

    @ConfigProperty(name = "motoria.verification.max-pending-per-user", defaultValue = "3")
    int maxPendingPerUser;

    public Optional<BigDecimal> price(VerificationLevel level) {
        Optional<BigDecimal> value = level == VerificationLevel.FULL ? fullPrice : basicPrice;
        return value.filter(price -> price.signum() > 0);
    }

    public String currency() {
        return currency;
    }

    public String country() {
        return country;
    }

    public String consentVersion() {
        return consentVersion;
    }

    public Duration reportLinkValidity() {
        return reportLinkValidity;
    }

    public int maxPendingPerUser() {
        return Math.max(1, maxPendingPerUser);
    }
}
