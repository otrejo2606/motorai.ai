package ai.motoria.messaging.service;

import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Configuration of the WhatsApp channel (add-whatsapp-asistente, design D9). The access token, the app secret and the
 * verify token only come from the secrets manager (environment), never from a file in the repository.
 */
@ApplicationScoped
public class WhatsAppSettings {

    @ConfigProperty(name = "motoria.whatsapp.gateway", defaultValue = "stub")
    String gateway;

    @ConfigProperty(name = "motoria.whatsapp.cloud.graph-url", defaultValue = "https://graph.facebook.com")
    String graphUrl;

    @ConfigProperty(name = "motoria.whatsapp.cloud.api-version", defaultValue = "v21.0")
    String apiVersion;

    @ConfigProperty(name = "motoria.whatsapp.cloud.phone-number-id")
    Optional<String> phoneNumberId;

    @ConfigProperty(name = "motoria.whatsapp.cloud.access-token")
    Optional<String> accessToken;

    @ConfigProperty(name = "motoria.whatsapp.cloud.app-secret")
    Optional<String> appSecret;

    @ConfigProperty(name = "motoria.whatsapp.cloud.verify-token")
    Optional<String> verifyToken;

    @ConfigProperty(name = "motoria.whatsapp.default-country-code", defaultValue = "506")
    String defaultCountryCode;

    @ConfigProperty(name = "motoria.whatsapp.portal-base-url", defaultValue = "http://localhost:5173")
    String portalBaseUrl;

    @ConfigProperty(name = "motoria.whatsapp.consent-version", defaultValue = "2026-12")
    String consentVersion;

    @ConfigProperty(name = "motoria.whatsapp.assistant.handoff-after-unknown", defaultValue = "2")
    int handoffAfterUnknown;

    @ConfigProperty(name = "motoria.whatsapp.handoff.notify-user-ids")
    Optional<List<String>> handoffNotifyUserIds;

    @ConfigProperty(name = "motoria.whatsapp.notifications.enabled", defaultValue = "false")
    boolean notificationsEnabled;

    @ConfigProperty(name = "motoria.whatsapp.templates.language", defaultValue = "es")
    String templateLanguage;

    @ConfigProperty(name = "motoria.whatsapp.templates.verification-update", defaultValue = "motoria_verificacion_estado")
    String templateVerificationUpdate;

    @ConfigProperty(name = "motoria.whatsapp.templates.coverage-update", defaultValue = "motoria_respaldo_estado")
    String templateCoverageUpdate;

    @ConfigProperty(name = "motoria.whatsapp.templates.reopen", defaultValue = "motoria_retomar_conversacion")
    String templateReopen;

    @ConfigProperty(name = "motoria.whatsapp.templates.insurance-renewal", defaultValue = "motoria_garaje_seguro")
    String templateInsuranceRenewal;

    public String gateway() {
        return gateway;
    }

    public boolean simulator() {
        return !"cloud-api".equalsIgnoreCase(gateway);
    }

    public String graphUrl() {
        return graphUrl;
    }

    public String apiVersion() {
        return apiVersion;
    }

    public String phoneNumberId() {
        return phoneNumberId.orElse(null);
    }

    public String accessToken() {
        return accessToken.orElse(null);
    }

    public String appSecret() {
        return appSecret.orElse(null);
    }

    public String verifyToken() {
        return verifyToken.orElse(null);
    }

    public String defaultCountryCode() {
        return defaultCountryCode;
    }

    public String portalBaseUrl() {
        return portalBaseUrl.endsWith("/") ? portalBaseUrl.substring(0, portalBaseUrl.length() - 1) : portalBaseUrl;
    }

    public String consentVersion() {
        return consentVersion;
    }

    public int handoffAfterUnknown() {
        return Math.max(1, handoffAfterUnknown);
    }

    /** Operators told in their inbox (and e-mail) when a conversation goes to a person; invalid ids are skipped. */
    public List<UUID> handoffNotifyUserIds() {
        return handoffNotifyUserIds.orElse(List.of()).stream()
                .map(String::strip)
                .filter(value -> value.matches("^[0-9a-fA-F-]{36}$"))
                .map(UUID::fromString)
                .toList();
    }

    public boolean notificationsEnabled() {
        return notificationsEnabled;
    }

    public String templateLanguage() {
        return templateLanguage;
    }

    public String template(TemplateKey key) {
        return switch (key) {
            case VERIFICATION_UPDATE -> templateVerificationUpdate;
            case COVERAGE_UPDATE -> templateCoverageUpdate;
            case REOPEN -> templateReopen;
            case INSURANCE_RENEWAL -> templateInsuranceRenewal;
        };
    }
}
