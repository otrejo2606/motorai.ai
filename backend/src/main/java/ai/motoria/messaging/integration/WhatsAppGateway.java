package ai.motoria.messaging.integration;

import java.util.List;

/**
 * Port to the WhatsApp channel (add-whatsapp-asistente, design D1), selected by {@code motoria.whatsapp.gateway}:
 * {@code stub} (simulator, no network; default in development and demo) or {@code cloud-api} (Meta WhatsApp Cloud API).
 * Adapters never log message texts or phone numbers.
 */
public interface WhatsAppGateway {

    String name();

    /** Whether the adapter has what it needs to send (the stub always does). */
    boolean configured();

    /** Free-form text: Meta accepts it only within the 24-hour window (the caller checks it first). */
    SendResult sendText(String to, String body);

    /** Pre-approved template: the only message allowed outside the window. */
    SendResult sendTemplate(String to, TemplateMessage template);

    record TemplateMessage(String name, String language, List<String> bodyParameters) {
    }

    record SendResult(String providerMessageId) {
    }
}
