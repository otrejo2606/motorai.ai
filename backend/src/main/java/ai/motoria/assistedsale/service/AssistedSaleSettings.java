package ai.motoria.assistedsale.service;

import ai.motoria.assistedsale.domain.AssistedSaleTerms;
import ai.motoria.common.port.ExchangeRatePort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;

/** Terms of the assisted sale from configuration (add-plan-maestro-comercial D6); never from the client. */
@ApplicationScoped
public class AssistedSaleSettings {

    @ConfigProperty(name = "motoria.assisted-sale.enabled", defaultValue = "true")
    boolean enabled;

    @ConfigProperty(name = "motoria.assisted-sale.terms-version", defaultValue = "2026-12-21")
    String termsVersion;

    @ConfigProperty(name = "motoria.assisted-sale.currency", defaultValue = "USD")
    String currency;

    @ConfigProperty(name = "motoria.assisted-sale.private.rate", defaultValue = "0.01")
    BigDecimal privateRate;

    @ConfigProperty(name = "motoria.assisted-sale.private.min", defaultValue = "100")
    BigDecimal privateMin;

    @ConfigProperty(name = "motoria.assisted-sale.private.max", defaultValue = "500")
    BigDecimal privateMax;

    @ConfigProperty(name = "motoria.assisted-sale.dealer.rate", defaultValue = "0.005")
    BigDecimal dealerRate;

    @ConfigProperty(name = "motoria.assisted-sale.dealer.min", defaultValue = "75")
    BigDecimal dealerMin;

    @ConfigProperty(name = "motoria.assisted-sale.dealer.max", defaultValue = "250")
    BigDecimal dealerMax;

    @ConfigProperty(name = "motoria.assisted-sale.attribution-days", defaultValue = "30")
    int attributionDays;

    @ConfigProperty(name = "motoria.assisted-sale.verification-credit", defaultValue = "29")
    BigDecimal verificationCredit;

    @ConfigProperty(name = "motoria.assisted-sale.usd-crc-rate", defaultValue = "505.00")
    BigDecimal usdCrcRate;

    @Inject
    ExchangeRatePort dailyRate;

    public boolean enabled() {
        return enabled;
    }

    public String termsVersion() {
        return termsVersion;
    }

    public String currency() {
        return currency;
    }

    /**
     * The daily BCCR reference rate in force (add-tipo-cambio-bccr), or the configured one when none is loaded. The
     * sale stores the rate it used when the final price is set (frozen).
     */
    public BigDecimal usdCrcRate() {
        return dailyRate == null ? usdCrcRate : dailyRate.colonesPerDollarOr(usdCrcRate);
    }

    /** Current terms for a private seller or an agency. */
    public AssistedSaleTerms terms(boolean dealer) {
        return dealer
                ? new AssistedSaleTerms(termsVersion, dealerRate, dealerMin, dealerMax, currency, attributionDays,
                verificationCredit)
                : new AssistedSaleTerms(termsVersion, privateRate, privateMin, privateMax, currency, attributionDays,
                verificationCredit);
    }
}
