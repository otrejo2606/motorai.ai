package ai.motoria.coverage.domain;

import java.util.regex.Pattern;

/**
 * Identification of the policyholder in Costa Rica: cédula de identidad (9 digits, the format 1-0234-0567 is accepted)
 * or DIMEX (11 or 12 digits).
 */
public enum HolderIdType {
    CEDULA(Pattern.compile("^[1-9]\\d{8}$")),
    DIMEX(Pattern.compile("^\\d{11,12}$"));

    private final Pattern format;

    HolderIdType(Pattern format) {
        this.format = format;
    }

    /** @return the digits only, or null when the number does not match the format of the type */
    public String normalize(String number) {
        if (number == null) {
            return null;
        }
        String digits = number.replaceAll("[\\s-]", "");
        return format.matcher(digits).matches() ? digits : null;
    }

    /** Masked for every view: only the last four digits («*****0567»). */
    public static String mask(String number) {
        if (number == null || number.isBlank()) {
            return null;
        }
        String digits = number.replaceAll("[^0-9*]", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return "*".repeat(digits.length() - 4) + digits.substring(digits.length() - 4);
    }
}
