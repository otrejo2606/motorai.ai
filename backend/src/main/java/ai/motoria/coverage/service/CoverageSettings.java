package ai.motoria.coverage.service;

import ai.motoria.coverage.domain.ClaimSla;
import ai.motoria.coverage.domain.ClaimStatus;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Configuration of add-respaldo-aliados. Prices, premiums and target times are configuration, never code; an included
 * warranty is offered only when the collective policy, its claims channel and the premium are configured (owner gate
 * 0.7) and online payment is available.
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

    /** Configured enough to be offered (payments are checked by the caller). */
    public boolean includedConfigured() {
        return includedSurcharge().isPresent() && includedPolicyNumber().isPresent()
                && includedClaimsChannel().isPresent() && includedPremium().isPresent();
    }
}
