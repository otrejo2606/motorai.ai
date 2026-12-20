package ai.motoria.verification.domain;

import java.util.Locale;

/**
 * Plate as typed by the person, same rule as {@code normalizePlate} of the portal (verifyRequest.ts): upper case,
 * letters, digits and dashes, at most 12 characters. The vehicle module applies its country format when the backoffice
 * queries the registry.
 */
public final class VerificationPlate {

    public static final int MAX_LENGTH = 12;
    public static final int MIN_LENGTH = 3;

    private VerificationPlate() {
    }

    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder plate = new StringBuilder();
        for (char character : value.toUpperCase(Locale.ROOT).toCharArray()) {
            if ((character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9') || character == '-') {
                plate.append(character);
                if (plate.length() == MAX_LENGTH) {
                    break;
                }
            }
        }
        return plate.toString();
    }

    public static boolean isValid(String normalized) {
        if (normalized == null || normalized.length() < MIN_LENGTH) {
            return false;
        }
        return normalized.chars().anyMatch(Character::isDigit);
    }
}
