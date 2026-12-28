package ai.motoria.notary.service;

import ai.motoria.notary.domain.CaseDocumentType;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration of the notarial file (motoria.notary.case.*, add-modulo-notarios). Defaults in code so the test profile
 * and the demo need no values.
 */
@ApplicationScoped
public class NotaryCaseSettings {

    /** Documents every file requires (the notary may add the legal-entity certificate or the special power). */
    @ConfigProperty(name = "motoria.notary.case.required-documents",
            defaultValue = "SELLER_ID,BUYER_ID,REGISTRY_CERTIFICATE,PRICE_PAYMENT_PROOF")
    String requiredDocuments;

    @ConfigProperty(name = "motoria.notary.case.otp.ttl", defaultValue = "PT10M")
    Duration otpTtl;

    @ConfigProperty(name = "motoria.notary.case.otp.max-attempts", defaultValue = "5")
    int otpMaxAttempts;

    /** Initial send plus resends of one challenge. */
    @ConfigProperty(name = "motoria.notary.case.otp.max-sends", defaultValue = "4")
    int otpMaxSends;

    @ConfigProperty(name = "motoria.notary.case.otp.resend-interval", defaultValue = "PT45S")
    Duration otpResendInterval;

    /** New code challenges a party may open in 24 hours in one file (each allows a few resends). */
    @ConfigProperty(name = "motoria.notary.case.otp.max-challenges-per-day", defaultValue = "6")
    int otpMaxChallengesPerDay;

    /**
     * Range of the fees a notary may agree without the backoffice, as a percentage of the reference tariff (Decreto
     * 43704-JP-MEIC). Fees outside the range wait for the backoffice before the parties can pay.
     */
    @ConfigProperty(name = "motoria.notary.case.fees.min-pct-of-tariff", defaultValue = "100")
    int feeMinPctOfTariff;

    @ConfigProperty(name = "motoria.notary.case.fees.max-pct-of-tariff", defaultValue = "125")
    int feeMaxPctOfTariff;

    /** Channels offered to the parties; a channel without a provider is refused by the sender. */
    @ConfigProperty(name = "motoria.notary.case.otp.channels", defaultValue = "SMS,WHATSAPP,EMAIL")
    String otpChannels;

    /** Years the file is kept after the registration (Ley 8968: no longer than needed); then it is deleted. */
    @ConfigProperty(name = "motoria.notary.case.retention-years", defaultValue = "10")
    int retentionYears;

    @ConfigProperty(name = "motoria.notary.case.retention-job.enabled", defaultValue = "true")
    boolean retentionJobEnabled;

    /** GAUDI Móvil (BCCR) certified digital signature: off until the agreement and the rules allow it. */
    @ConfigProperty(name = "motoria.notary.digital-signature.enabled", defaultValue = "false")
    boolean digitalSignatureEnabled;

    /** disabled (default) or fake (tests and demos only). */
    @ConfigProperty(name = "motoria.notary.digital-signature.provider", defaultValue = "disabled")
    String digitalSignatureProvider;

    /** Views of the same person are logged once per window. */
    @ConfigProperty(name = "motoria.notary.case.view-log-window", defaultValue = "PT15M")
    Duration viewLogWindow;

    /** add-tramite-notarial-externo: notaries may open files of vehicles that were not sold through Motoria. */
    @ConfigProperty(name = "motoria.notary.external.enabled", defaultValue = "true")
    boolean externalEnabled;

    /** How long the invitation link of a party works. */
    @ConfigProperty(name = "motoria.notary.external.invite-ttl", defaultValue = "P14D")
    Duration externalInviteTtl;

    /** Links one invitation may get in all (the first one and the resends). */
    @ConfigProperty(name = "motoria.notary.external.invite-max-sends", defaultValue = "5")
    int externalInviteMaxSends;

    /** Open external files one notary may have at once (a brake on abuse, not a business limit). */
    @ConfigProperty(name = "motoria.notary.external.max-open-per-notary", defaultValue = "200")
    int externalMaxOpenPerNotary;

    @ConfigProperty(name = "motoria.notification.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    public boolean externalEnabled() {
        return externalEnabled;
    }

    public Duration externalInviteTtl() {
        return externalInviteTtl;
    }

    public int externalInviteMaxSends() {
        return Math.max(externalInviteMaxSends, 1);
    }

    public int externalMaxOpenPerNotary() {
        return Math.max(externalMaxOpenPerNotary, 1);
    }

    /** Address of the portal without the final slash. */
    public String portalBaseUrl() {
        return portalBaseUrl.endsWith("/") ? portalBaseUrl.substring(0, portalBaseUrl.length() - 1) : portalBaseUrl;
    }

    public List<CaseDocumentType> requiredDocuments() {
        List<CaseDocumentType> types = new ArrayList<>();
        for (String part : requiredDocuments.split(",")) {
            String name = part.trim();
            if (!name.isEmpty()) {
                types.add(CaseDocumentType.valueOf(name));
            }
        }
        return types;
    }

    public Duration otpTtl() {
        return otpTtl;
    }

    public int otpMaxAttempts() {
        return Math.max(otpMaxAttempts, 1);
    }

    public int otpMaxSends() {
        return Math.max(otpMaxSends, 1);
    }

    public Duration otpResendInterval() {
        return otpResendInterval;
    }

    public int otpMaxChallengesPerDay() {
        return Math.max(otpMaxChallengesPerDay, 1);
    }

    public int feeMinPctOfTariff() {
        return Math.max(feeMinPctOfTariff, 0);
    }

    public int feeMaxPctOfTariff() {
        return Math.max(feeMaxPctOfTariff, feeMinPctOfTariff());
    }

    /** Whether agreed fees are within the configured range of the reference fees (true when there is no reference). */
    public boolean feesWithinRange(java.math.BigDecimal agreed, java.math.BigDecimal reference) {
        if (agreed == null || reference == null || reference.signum() <= 0) {
            return agreed == null;
        }
        java.math.BigDecimal hundred = java.math.BigDecimal.valueOf(100);
        java.math.BigDecimal min = reference.multiply(java.math.BigDecimal.valueOf(feeMinPctOfTariff())).divide(hundred);
        java.math.BigDecimal max = reference.multiply(java.math.BigDecimal.valueOf(feeMaxPctOfTariff())).divide(hundred);
        return agreed.compareTo(min) >= 0 && agreed.compareTo(max) <= 0;
    }

    public List<String> otpChannels() {
        List<String> channels = new ArrayList<>();
        for (String part : otpChannels.split(",")) {
            if (!part.isBlank()) {
                channels.add(part.trim());
            }
        }
        return channels;
    }

    public int retentionYears() {
        return retentionYears;
    }

    public boolean retentionJobEnabled() {
        return retentionJobEnabled;
    }

    public boolean digitalSignatureEnabled() {
        return digitalSignatureEnabled;
    }

    public String digitalSignatureProvider() {
        return digitalSignatureProvider;
    }

    public Duration viewLogWindow() {
        return viewLogWindow;
    }

    /** For tests. */
    public static NotaryCaseSettings defaults() {
        NotaryCaseSettings settings = new NotaryCaseSettings();
        settings.requiredDocuments = "SELLER_ID,BUYER_ID,REGISTRY_CERTIFICATE,PRICE_PAYMENT_PROOF";
        settings.otpTtl = Duration.ofMinutes(10);
        settings.otpMaxAttempts = 5;
        settings.otpMaxSends = 4;
        settings.otpResendInterval = Duration.ofSeconds(45);
        settings.otpChannels = "SMS,WHATSAPP,EMAIL";
        settings.otpMaxChallengesPerDay = 6;
        settings.feeMinPctOfTariff = 100;
        settings.feeMaxPctOfTariff = 125;
        settings.retentionYears = 10;
        settings.retentionJobEnabled = false;
        settings.digitalSignatureEnabled = false;
        settings.digitalSignatureProvider = "disabled";
        settings.viewLogWindow = Duration.ofMinutes(15);
        settings.externalEnabled = true;
        settings.externalInviteTtl = Duration.ofDays(14);
        settings.externalInviteMaxSends = 5;
        settings.externalMaxOpenPerNotary = 200;
        settings.portalBaseUrl = "http://localhost:5173";
        return settings;
    }
}
