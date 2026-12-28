package ai.motoria.messaging.service;

import ai.motoria.messaging.integration.WhatsAppGateway.TemplateMessage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Arrays;
import java.util.List;

/**
 * Registry of the templates (add-whatsapp-asistente, design D5): the only messages allowed outside the 24-hour window.
 * Parameters are cut to what Meta accepts (no line breaks, at most 1024 characters each).
 */
@ApplicationScoped
public class TemplateRegistry {

    static final int MAX_PARAMETER = 1024;

    @Inject
    WhatsAppSettings settings;

    public TemplateMessage build(TemplateKey key, List<String> parameters) {
        if (parameters.size() != key.parameters()) {
            throw new IllegalArgumentException("Template " + key + " takes " + key.parameters() + " parameters");
        }
        List<String> clean = parameters.stream().map(TemplateRegistry::clean).toList();
        return new TemplateMessage(settings.template(key), settings.templateLanguage(), clean);
    }

    public List<Entry> entries() {
        return Arrays.stream(TemplateKey.values())
                .map(key -> new Entry(key, settings.template(key), settings.templateLanguage(), key.parameters(),
                        key.category()))
                .toList();
    }

    static String clean(String value) {
        String text = value == null ? "" : value.replaceAll("[\\r\\n\\t]+", " ").replaceAll(" {4,}", "   ").strip();
        if (text.isEmpty()) {
            text = "-";
        }
        return text.length() > MAX_PARAMETER ? text.substring(0, MAX_PARAMETER) : text;
    }

    public record Entry(TemplateKey key, String name, String language, int parameters, String category) {
    }
}
