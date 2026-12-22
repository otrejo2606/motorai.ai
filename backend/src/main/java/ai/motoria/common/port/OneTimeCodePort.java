package ai.motoria.common.port;

import java.util.UUID;

/**
 * Sends a one-time code to a person by SMS, WhatsApp or e-mail (add-modulo-notarios D2), implemented by
 * {@code notification}. The code is never stored by the sender nor written to logs (only the development echo, off by
 * default, prints it for local demos). The caller keeps only its keyed hash.
 */
public interface OneTimeCodePort {

    /**
     * @param channel SMS, WHATSAPP or EMAIL
     * @param purpose plain Spanish text that says what the code is for (no personal data)
     */
    Delivery send(UUID userId, String channel, String purpose, String code);

    /** Where the code would go, masked (••• ••• 1234 or c•••@dominio), or null when the person has no such contact. */
    String maskedDestination(UUID userId, String channel);

    /**
     * @param failure null when sent; NO_DESTINATION (no phone or e-mail in the profile) or CHANNEL_UNAVAILABLE (no
     *                provider configured for the channel)
     */
    record Delivery(boolean sent, String maskedDestination, String failure) {
        public static final String NO_DESTINATION = "NO_DESTINATION";
        public static final String CHANNEL_UNAVAILABLE = "CHANNEL_UNAVAILABLE";
    }
}
