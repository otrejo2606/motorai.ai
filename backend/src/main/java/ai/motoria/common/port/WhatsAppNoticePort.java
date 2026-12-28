package ai.motoria.common.port;

import java.util.UUID;

/**
 * Implemented by {@code messaging} (add-mi-garaje): a proactive WhatsApp notice by approved template to the numbers of a
 * person that gave their consent to WhatsApp notices. Behind {@code motoria.whatsapp.notifications.enabled}: when the
 * proactive templates are off, nothing leaves Motoria and the caller only records {@link Outcome#DISABLED}.
 */
public interface WhatsAppNoticePort {

    /**
     * @param text the template parameter, plain Spanish text (no line breaks)
     */
    Outcome send(UUID userId, Notice notice, String text);

    enum Notice {
        /** «Mi Garaje»: the insurance of a car expires soon. */
        INSURANCE_RENEWAL
    }

    enum Outcome {
        /** At least one opted-in conversation got the template. */
        SENT,
        /** Proactive templates are off: only recorded. */
        DISABLED,
        /** The person has no number with consent to WhatsApp notices. */
        NO_CONSENT,
        /** The send failed; the inbox notice still exists. */
        FAILED
    }
}
