package ai.motoria.coverage.service;

import ai.motoria.common.port.ExchangeRatePort;
import ai.motoria.coverage.domain.ClaimSla;
import ai.motoria.coverage.domain.ClaimStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Configuration of add-respaldo-aliados. Prices, premiums and target times are configuration, never code.
 * <ul>
 * <li>D12: the mechanical warranty is an optional product the buyer chooses and the provider quotes; the starting prices
 * of its plans are configuration. The warranty included in the certification (D11, replaced) is off by default.</li>
 * <li>D13: insurance requests go through a configurable insurance broker (name and license); Motoria records no income
 * from insurance unless explicitly enabled.</li>
 * <li>D14: insurance is quoted online through a configurable adapter (simulator, Broker Nexus or manual); the contact
 * request stays only as the fallback.</li>
 * </ul>
 */
@ApplicationScoped
public class CoverageSettings {

    @ConfigProperty(name = "motoria.coverage.consent-version", defaultValue = "2026-12")
    String consentVersion;

    @ConfigProperty(name = "motoria.coverage.attribution-days", defaultValue = "30")
    int attributionDays;

    /** Whether partners are signed: the home shows «con aliados en negociación» while false. */
    @ConfigProperty(name = "motoria.coverage.partners-live", defaultValue = "false")
    boolean partnersLive;

    @ConfigProperty(name = "motoria.coverage.claims.sla.reported", defaultValue = "PT1H")
    Duration slaReported;

    @ConfigProperty(name = "motoria.coverage.claims.sla.in-review", defaultValue = "PT4H")
    Duration slaInReview;

    @ConfigProperty(name = "motoria.coverage.claims.sla.diagnosis", defaultValue = "PT48H")
    Duration slaDiagnosis;

    @ConfigProperty(name = "motoria.coverage.claims.sla.quoted", defaultValue = "PT24H")
    Duration slaQuoted;

    /** D11 replaced by D12 (Plan maestro): the included warranty is no longer offered unless turned back on. */
    @ConfigProperty(name = "motoria.coverage.included.enabled", defaultValue = "false")
    boolean includedEnabled;

    @ConfigProperty(name = "motoria.coverage.included.surcharge", defaultValue = "74")
    Optional<BigDecimal> includedSurcharge;

    /** Price of the certification with the warranty, shown to the seller as reference (pricing simulator). */
    @ConfigProperty(name = "motoria.coverage.included.total-reference", defaultValue = "173")
    Optional<BigDecimal> includedTotalReference;

    @ConfigProperty(name = "motoria.coverage.included.currency", defaultValue = "USD")
    String includedCurrency;

    @ConfigProperty(name = "motoria.coverage.included.plan-months", defaultValue = "3")
    int includedPlanMonths;

    @ConfigProperty(name = "motoria.coverage.included.terms-version", defaultValue = "2026-12")
    String includedTermsVersion;

    @ConfigProperty(name = "motoria.coverage.included.policy-number")
    Optional<String> includedPolicyNumber;

    @ConfigProperty(name = "motoria.coverage.included.claims-channel")
    Optional<String> includedClaimsChannel;

    @ConfigProperty(name = "motoria.coverage.included.partner-id")
    Optional<String> includedPartnerId;

    @ConfigProperty(name = "motoria.coverage.included.premium")
    Optional<BigDecimal> includedPremium;

    @ConfigProperty(name = "motoria.coverage.included.premium-due", defaultValue = "P15D")
    Duration includedPremiumDue;

    @ConfigProperty(name = "motoria.coverage.included.max-claim-amount")
    Optional<BigDecimal> includedMaxClaim;

    @ConfigProperty(name = "motoria.coverage.included.waiting-days", defaultValue = "30")
    int includedWaitingDays;

    @ConfigProperty(name = "motoria.coverage.included.waiting-km", defaultValue = "1000")
    int includedWaitingKm;

    // ---------- D12: optional warranty chosen by the buyer ----------

    /** Starting price of each plan in months (24 months is reserved for a later stage). */
    @ConfigProperty(name = "motoria.coverage.warranty.plan-prices", defaultValue = "3:99,6:199,12:349,24:599")
    String warrantyPlanPrices;

    /** Plans the buyer can choose now. */
    @ConfigProperty(name = "motoria.coverage.warranty.enabled-months", defaultValue = "3,6,12")
    String warrantyEnabledMonths;

    @ConfigProperty(name = "motoria.coverage.warranty.currency", defaultValue = "USD")
    String warrantyCurrency;

    /** Exclusion codes shown before asking (the portal translates them). */
    @ConfigProperty(name = "motoria.coverage.warranty.exclusions",
            defaultValue = "PREEXISTING,WEAR_PARTS,MAINTENANCE,ACCIDENT_MISUSE,MODIFICATIONS,COMMERCIAL_USE")
    String warrantyExclusions;

    /** Empty until the provider confirms it in writing: the portal says «por confirmar con el aliado». */
    @ConfigProperty(name = "motoria.coverage.warranty.deductible")
    Optional<BigDecimal> warrantyDeductible;

    @ConfigProperty(name = "motoria.coverage.warranty.max-claim-amount")
    Optional<BigDecimal> warrantyMaxClaim;

    @ConfigProperty(name = "motoria.coverage.warranty.waiting-days", defaultValue = "30")
    int warrantyWaitingDays;

    @ConfigProperty(name = "motoria.coverage.warranty.waiting-km", defaultValue = "1000")
    int warrantyWaitingKm;

    @ConfigProperty(name = "motoria.coverage.warranty.workshops")
    Optional<String> warrantyWorkshops;

    @ConfigProperty(name = "motoria.coverage.warranty.terms-version", defaultValue = "2026-12")
    String warrantyTermsVersion;

    // ---------- D13: insurance through a broker ----------

    @ConfigProperty(name = "motoria.coverage.insurance-broker.enabled", defaultValue = "true")
    boolean brokerEnabled;

    /** Name shown to the client («Solicitar contacto de …»). The demo uses a fictitious broker. */
    @ConfigProperty(name = "motoria.coverage.insurance-broker.name", defaultValue = "Corredora Demo (ficticia)")
    String brokerName;

    @ConfigProperty(name = "motoria.coverage.insurance-broker.license", defaultValue = "Licencia de demostración (ficticia)")
    Optional<String> brokerLicense;

    /** The broker's partner row; when empty, the first active partner of type INSURANCE_BROKER. */
    @ConfigProperty(name = "motoria.coverage.insurance-broker.partner-id")
    Optional<String> brokerPartnerId;

    /** Motoria budgets zero income from insurance (Plan maestro): attribution lines carry 0 unless this is on. */
    @ConfigProperty(name = "motoria.coverage.insurance.remuneration-enabled", defaultValue = "false")
    boolean insuranceRemunerationEnabled;

    // ---------- D14: online insurance quote ----------

    /** simulator (demo), brokernexus (through OmniaBrain), manual (the backoffice loads the options) or off. */
    @ConfigProperty(name = "motoria.coverage.insurance-quote.adapter", defaultValue = "manual")
    String quoteAdapter;

    /** Version of the consent to send the quote data to Broker Nexus and to the broker (GSI). */
    @ConfigProperty(name = "motoria.coverage.insurance-quote.consent-version", defaultValue = "2026-12-COT")
    String quoteConsentVersion;

    /** Name of the quoting platform shown in the consent (Broker Nexus, OmniaBrain's broker). */
    @ConfigProperty(name = "motoria.coverage.insurance-quote.platform-name", defaultValue = "Broker Nexus")
    String quotePlatformName;

    /** Days the simulator holds its prices. */
    @ConfigProperty(name = "motoria.coverage.insurance-quote.validity-days", defaultValue = "15")
    int quoteValidityDays;

    /** A quote still without options after this time expires (the client is told to ask for contact). */
    @ConfigProperty(name = "motoria.coverage.insurance-quote.quoting-timeout", defaultValue = "PT72H")
    Duration quoteQuotingTimeout;

    /** Reference exchange rate of the simulator for quotes in dollars (fixed amounts are defined in colones). */
    @ConfigProperty(name = "motoria.coverage.insurance-quote.simulator.usd-crc-rate", defaultValue = "505")
    BigDecimal quoteSimulatorUsdRate;

    @Inject
    ExchangeRatePort dailyRate;

    public String consentVersion() {
        return consentVersion;
    }

    public Duration attributionWindow() {
        return Duration.ofDays(Math.max(1, attributionDays));
    }

    public boolean partnersLive() {
        return partnersLive;
    }

    public ClaimSla claimSla() {
        return new ClaimSla(Map.of(ClaimStatus.REPORTED, slaReported, ClaimStatus.IN_REVIEW, slaInReview,
                ClaimStatus.DIAGNOSIS, slaDiagnosis, ClaimStatus.QUOTED, slaQuoted));
    }

    public boolean includedEnabled() {
        return includedEnabled;
    }

    /** Starting prices by months, in the configured order (malformed pairs are skipped). */
    public Map<Integer, BigDecimal> warrantyPlanPrices() {
        Map<Integer, BigDecimal> prices = new LinkedHashMap<>();
        for (String pair : split(warrantyPlanPrices)) {
            String[] parts = pair.split(":");
            if (parts.length != 2) {
                continue;
            }
            try {
                int months = Integer.parseInt(parts[0].strip());
                BigDecimal price = new BigDecimal(parts[1].strip());
                if (months >= 1 && months <= 60 && price.signum() >= 0) {
                    prices.put(months, price);
                }
            } catch (NumberFormatException ignored) {
                // skipped
            }
        }
        return prices;
    }

    public Set<Integer> warrantyEnabledMonths() {
        Set<Integer> months = new LinkedHashSet<>();
        for (String value : split(warrantyEnabledMonths)) {
            try {
                months.add(Integer.parseInt(value));
            } catch (NumberFormatException ignored) {
                // skipped
            }
        }
        return months;
    }

    public String warrantyCurrency() {
        return warrantyCurrency;
    }

    public List<String> warrantyExclusions() {
        return split(warrantyExclusions);
    }

    public Optional<BigDecimal> warrantyDeductible() {
        return warrantyDeductible.filter(value -> value.signum() >= 0);
    }

    public Optional<BigDecimal> warrantyMaxClaim() {
        return warrantyMaxClaim.filter(value -> value.signum() > 0);
    }

    public int warrantyWaitingDays() {
        return Math.max(0, warrantyWaitingDays);
    }

    public int warrantyWaitingKm() {
        return Math.max(0, warrantyWaitingKm);
    }

    public Optional<String> warrantyWorkshops() {
        return warrantyWorkshops.filter(value -> !value.isBlank()).map(String::strip);
    }

    public String warrantyTermsVersion() {
        return warrantyTermsVersion;
    }

    public boolean brokerEnabled() {
        return brokerEnabled && brokerName != null && !brokerName.isBlank();
    }

    public String brokerName() {
        return brokerName == null ? "" : brokerName.strip();
    }

    public Optional<String> brokerLicense() {
        return brokerLicense.filter(value -> !value.isBlank()).map(String::strip);
    }

    public Optional<UUID> brokerPartnerId() {
        try {
            return brokerPartnerId.filter(value -> !value.isBlank()).map(value -> UUID.fromString(value.strip()));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public String quoteAdapter() {
        return quoteAdapter == null ? "" : quoteAdapter.strip();
    }

    public String quoteConsentVersion() {
        return quoteConsentVersion;
    }

    public String quotePlatformName() {
        return quotePlatformName == null || quotePlatformName.isBlank() ? "Broker Nexus" : quotePlatformName.strip();
    }

    public int quoteValidityDays() {
        return Math.max(1, quoteValidityDays);
    }

    public Duration quoteQuotingTimeout() {
        return quoteQuotingTimeout == null || quoteQuotingTimeout.isNegative() || quoteQuotingTimeout.isZero()
                ? Duration.ofHours(72) : quoteQuotingTimeout;
    }

    /** The daily BCCR reference rate in force (add-tipo-cambio-bccr), or the configured one when none is loaded. */
    public BigDecimal quoteSimulatorUsdRate() {
        BigDecimal configured = quoteSimulatorUsdRate == null || quoteSimulatorUsdRate.signum() <= 0
                ? new BigDecimal("505") : quoteSimulatorUsdRate;
        return dailyRate == null ? configured : dailyRate.colonesPerDollarOr(configured);
    }

    public boolean insuranceRemunerationEnabled() {
        return insuranceRemunerationEnabled;
    }

    /** Target times of a claim in hours (review, diagnosis, provider decision), shown before asking for a warranty. */
    public Duration slaInReview() {
        return slaInReview;
    }

    public Duration slaDiagnosis() {
        return slaDiagnosis;
    }

    public Duration slaQuoted() {
        return slaQuoted;
    }

    private static List<String> split(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split(",")).map(String::strip).filter(item -> !item.isEmpty()).toList();
    }

    public Optional<BigDecimal> includedSurcharge() {
        return includedSurcharge.filter(value -> value.signum() > 0);
    }

    public Optional<BigDecimal> includedTotalReference() {
        return includedTotalReference.filter(value -> value.signum() > 0);
    }

    public String includedCurrency() {
        return includedCurrency;
    }

    public int includedPlanMonths() {
        return Math.max(1, includedPlanMonths);
    }

    public String includedTermsVersion() {
        return includedTermsVersion;
    }

    public Optional<String> includedPolicyNumber() {
        return includedPolicyNumber.filter(value -> !value.isBlank());
    }

    public Optional<String> includedClaimsChannel() {
        return includedClaimsChannel.filter(value -> !value.isBlank());
    }

    public Optional<UUID> includedPartnerId() {
        try {
            return includedPartnerId.filter(value -> !value.isBlank()).map(value -> UUID.fromString(value.strip()));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public Optional<BigDecimal> includedPremium() {
        return includedPremium.filter(value -> value.signum() >= 0);
    }

    public Duration includedPremiumDue() {
        return includedPremiumDue;
    }

    public Optional<BigDecimal> includedMaxClaim() {
        return includedMaxClaim;
    }

    public int includedWaitingDays() {
        return Math.max(0, includedWaitingDays);
    }

    public int includedWaitingKm() {
        return Math.max(0, includedWaitingKm);
    }

    /** Turned on and configured enough to be offered (payments are checked by the caller). */
    public boolean includedConfigured() {
        return includedEnabled && includedSurcharge().isPresent() && includedPolicyNumber().isPresent()
                && includedClaimsChannel().isPresent() && includedPremium().isPresent();
    }
}
