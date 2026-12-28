package ai.motoria.coverage.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;

/** Settings of add-respaldo-aliados for unit tests of other packages. */
public final class CoverageSettingsFixture {

    private CoverageSettingsFixture() {
    }

    public static CoverageSettings quotes(String adapter) {
        CoverageSettings settings = new CoverageSettings();
        settings.consentVersion = "2026-12";
        settings.attributionDays = 30;
        settings.brokerEnabled = true;
        settings.brokerName = "Corredora Demo (ficticia)";
        settings.brokerLicense = Optional.of("SC-DEMO-00");
        settings.brokerPartnerId = Optional.empty();
        settings.quoteAdapter = adapter;
        settings.quoteConsentVersion = "2026-12-COT";
        settings.quotePlatformName = "Broker Nexus";
        settings.quoteValidityDays = 15;
        settings.quoteQuotingTimeout = Duration.ofHours(72);
        settings.quoteSimulatorUsdRate = new BigDecimal("505");
        return settings;
    }
}
