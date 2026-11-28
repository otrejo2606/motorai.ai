package ai.motoria.notary.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Configuration of the notary module (motoria.notary.*). Defaults match application.properties so the test profile
 * needs no values.
 */
@ApplicationScoped
public class NotarySettings {

    @ConfigProperty(name = "motoria.notary.country", defaultValue = "CR")
    String country;

    @ConfigProperty(name = "motoria.notary.data-consent-version", defaultValue = "2026-11")
    String dataConsentVersion;

    @ConfigProperty(name = "motoria.notary.terms-version", defaultValue = "2026-11")
    String termsVersion;

    @ConfigProperty(name = "motoria.notary.expiry-warning-days", defaultValue = "30")
    int expiryWarningDays;

    @ConfigProperty(name = "motoria.notary.zone", defaultValue = "America/Costa_Rica")
    String zone;

    public String country() {
        return country;
    }

    public String dataConsentVersion() {
        return dataConsentVersion;
    }

    public String termsVersion() {
        return termsVersion;
    }

    public int expiryWarningDays() {
        return Math.max(expiryWarningDays, 0);
    }

    /** Today in Costa Rica: every expiry is a calendar date there. */
    public LocalDate today() {
        return LocalDate.now(ZoneId.of(zone));
    }
}
