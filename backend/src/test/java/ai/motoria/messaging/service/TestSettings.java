package ai.motoria.messaging.service;

import java.util.Optional;

/** Settings of the WhatsApp channel for unit tests (stub gateway, notices on). */
final class TestSettings {

    private TestSettings() {
    }

    static WhatsAppSettings create() {
        WhatsAppSettings settings = new WhatsAppSettings();
        settings.gateway = "stub";
        settings.graphUrl = "https://graph.facebook.com";
        settings.apiVersion = "v21.0";
        settings.phoneNumberId = Optional.empty();
        settings.accessToken = Optional.empty();
        settings.appSecret = Optional.empty();
        settings.verifyToken = Optional.empty();
        settings.defaultCountryCode = "506";
        settings.portalBaseUrl = "https://motoriacr.com/";
        settings.consentVersion = "2026-12";
        settings.handoffAfterUnknown = 2;
        settings.handoffNotifyUserIds = Optional.empty();
        settings.notificationsEnabled = true;
        settings.templateLanguage = "es";
        settings.templateVerificationUpdate = "motoria_verificacion_estado";
        settings.templateCoverageUpdate = "motoria_respaldo_estado";
        settings.templateReopen = "motoria_retomar_conversacion";
        settings.templateInsuranceRenewal = "motoria_garaje_seguro";
        return settings;
    }
}
