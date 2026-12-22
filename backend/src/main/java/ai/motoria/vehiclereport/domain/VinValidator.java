package ai.motoria.vehiclereport.domain;

import java.util.Locale;

/**
 * Vehicle identification number as ISO 3779 and 49 CFR 565 define it: 17 characters, letters and digits without I, O
 * and Q, and (mandatory only for vehicles built for North America) a check digit in the 9th position. Many cars in
 * Costa Rica were built for other markets: their chassis number is shorter or their 9th position is not a check digit.
 * Those are NOT errors, only vehicles the NHTSA does not cover.
 */
public final class VinValidator {

    public static final int LENGTH = 17;

    private static final String TRANSLITERATION = "ABCDEFGHJKLMNPRSTUVWXYZ";
    private static final int[] VALUES = {1, 2, 3, 4, 5, 6, 7, 8, 1, 2, 3, 4, 5, 7, 9, 2, 3, 4, 5, 6, 7, 8, 9};
    private static final int[] WEIGHTS = {8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2};

    public enum Validity {
        /** 17 valid characters and a correct check digit: a VIN the NHTSA can decode. */
        VALID,
        /** Not 17 characters, or characters a VIN cannot have: a chassis number of another market. */
        NOT_STANDARD,
        /** 17 valid characters whose 9th position is not the check digit: built for another market, or mistyped. */
        CHECK_DIGIT_MISMATCH
    }

    private VinValidator() {
    }

    /** Upper case without spaces, dashes or dots; null when nothing is left. */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        StringBuilder normalized = new StringBuilder();
        for (char character : value.toUpperCase(Locale.ROOT).toCharArray()) {
            if (character != ' ' && character != '-' && character != '.' && character != '\t') {
                normalized.append(character);
            }
        }
        return normalized.isEmpty() ? null : normalized.toString();
    }

    /** @param normalized a value of {@link #normalize(String)} */
    public static Validity validate(String normalized) {
        if (normalized == null || normalized.length() != LENGTH) {
            return Validity.NOT_STANDARD;
        }
        int sum = 0;
        for (int index = 0; index < LENGTH; index++) {
            int value = value(normalized.charAt(index));
            if (value < 0) {
                return Validity.NOT_STANDARD;
            }
            sum += value * WEIGHTS[index];
        }
        int remainder = sum % 11;
        char expected = remainder == 10 ? 'X' : (char) ('0' + remainder);
        return normalized.charAt(8) == expected ? Validity.VALID : Validity.CHECK_DIGIT_MISMATCH;
    }

    /**
     * What a reader who may not see the VIN gets: the manufacturer prefix (the first three characters, which only name
     * the maker) and the rest hidden. Null for a value too short to have a prefix.
     */
    public static String mask(String normalized) {
        if (normalized == null || normalized.length() < 6) {
            return null;
        }
        return normalized.substring(0, 3) + "*".repeat(normalized.length() - 3);
    }

    private static int value(char character) {
        if (character >= '0' && character <= '9') {
            return character - '0';
        }
        int index = TRANSLITERATION.indexOf(character);
        return index < 0 ? -1 : VALUES[index];
    }
}
