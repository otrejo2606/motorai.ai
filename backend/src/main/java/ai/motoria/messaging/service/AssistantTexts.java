package ai.motoria.messaging.service;

import jakarta.enterprise.context.ApplicationScoped;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Texts of the assistant from {@code messaging/assistant_es.properties} (add-whatsapp-asistente, design D7): Spanish,
 * «usted», editable without touching the code.
 */
@ApplicationScoped
public class AssistantTexts {

    private static final Locale SPANISH = Locale.forLanguageTag("es");
    private final ResourceBundle bundle = ResourceBundle.getBundle("messaging.assistant", SPANISH,
            ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));

    public String text(String key, Object... arguments) {
        String pattern = bundle.getString(key);
        return new MessageFormat(pattern, SPANISH).format(arguments);
    }

    public boolean has(String key) {
        return bundle.containsKey(key);
    }
}
