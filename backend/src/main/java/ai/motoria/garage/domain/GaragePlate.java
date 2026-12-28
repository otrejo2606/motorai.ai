package ai.motoria.garage.domain;

import java.util.Locale;

/**
 * Plate of a car in the garage, same rule as the verification orders and {@code normalizePlate} of the portal: upper
 * case, letters, digits and dashes, 3 to 12 characters, at least one digit. The {@link #key} drops the dashes so the
 * garage finds the same car in verification orders and inspections (the vehicle module stores letters and digits only).
 */
public final class GaragePlate {

    public static final int MAX_LENGTH = 12;
    public static final int MIN_LENGTH = 3;

    private GaragePlate() {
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
        return normalized != null && normalized.length() >= MIN_LENGTH && normalized.matches("^[A-Z0-9-]+$")
                && normalized.chars().anyMatch(Character::isDigit);
    }

    /** Letters and digits only: the key to compare plates across modules. */
    public static String key(String plate) {
        return normalize(plate).replace("-", "");
    }
}
