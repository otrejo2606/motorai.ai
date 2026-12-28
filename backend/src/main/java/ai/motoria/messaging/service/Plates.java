package ai.motoria.messaging.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Plate typed in the chat: same rule as {@code normalizePlate} of the portal (verifyRequest.ts) and VerificationPlate
 * (upper case, letters, digits and dashes, 3 to 12 characters, at least one digit). The verification module validates
 * it again when the order is placed.
 */
final class Plates {

    static final int MAX_LENGTH = 12;
    /** «Placa: BCD123» as the portal writes it in the prefilled WhatsApp message. */
    private static final Pattern PREFILLED = Pattern.compile("(?i)placa\\s*:\\s*([A-Za-z0-9-]{3,12})");

    private Plates() {
    }

    static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String plate = value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9-]", "");
        return plate.length() > MAX_LENGTH ? plate.substring(0, MAX_LENGTH) : plate;
    }

    static boolean isValid(String normalized) {
        return normalized != null && normalized.length() >= 3 && normalized.chars().anyMatch(Character::isDigit);
    }

    /**
     * The plate in a chat answer: «BCD 123» joins both parts; in a longer sentence («la placa es BCD123») the first
     * word with a digit is taken.
     */
    static String fromChat(String text) {
        if (text == null) {
            return "";
        }
        String[] words = text.strip().split("\\s+");
        if (words.length > 2) {
            for (String word : words) {
                String plate = normalize(word);
                if (isValid(plate)) {
                    return plate;
                }
            }
        }
        return normalize(text);
    }

    /** The plate of a prefilled message, or null. */
    static String prefilled(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = PREFILLED.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String plate = normalize(matcher.group(1));
        return isValid(plate) ? plate : null;
    }
}
