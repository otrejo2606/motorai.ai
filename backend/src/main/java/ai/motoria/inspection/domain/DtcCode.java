package ai.motoria.inspection.domain;

import ai.motoria.common.port.ObdProtocol;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Format of a diagnostic trouble code (add-lectura-obd, design D1). OBD-II (EOBD, JOBD): a letter P, B, C or U, a
 * digit 0 to 3 and three hexadecimal digits (P0301, U0100, P2A00), stored in upper case. OBD-I: the make's own number
 * of two to four digits ("12", "34").
 */
public final class DtcCode {

    public static final Pattern OBD2 = Pattern.compile("[PBCU][0-3][0-9A-F]{3}");
    public static final Pattern OBD1 = Pattern.compile("[0-9]{2,4}");

    private DtcCode() {
    }

    /** OBD-II: upper case without spaces or hyphens; OBD-I: the digits. Empty when the text is not a valid code. */
    public static Optional<String> normalize(ObdProtocol protocol, String value) {
        if (value == null) {
            return Optional.empty();
        }
        String code = value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        Pattern format = protocol == ObdProtocol.OBD_I && OBD1.matcher(code).matches() ? OBD1 : OBD2;
        return format.matcher(code).matches() ? Optional.of(code) : Optional.empty();
    }

    /** Format of the code itself: digits are OBD-I, a letter and four characters OBD-II. */
    public static ObdProtocol protocolOf(String code) {
        return code != null && OBD1.matcher(code).matches() ? ObdProtocol.OBD_I : ObdProtocol.OBD_II;
    }

    public static boolean isValid(String value) {
        return value != null && (OBD2.matcher(value).matches() || OBD1.matcher(value).matches());
    }

    /** System of an OBD-II code by its letter; null for OBD-I. */
    public static DtcSystem system(String code) {
        if (code == null || !OBD2.matcher(code).matches()) {
            return null;
        }
        return DtcSystem.ofLetter(code.charAt(0));
    }

    /**
     * Manufacturer-controlled ranges as Motoria reads them: every OBD-I code; OBD-II P1xxx and P3xxx; B, C and U with a
     * second digit 1 to 3. The rest is the generic (SAE) range.
     */
    public static boolean isManufacturerSpecific(String code) {
        if (code == null || !OBD2.matcher(code).matches()) {
            return true;
        }
        char letter = code.charAt(0);
        char digit = code.charAt(1);
        if (letter == 'P') {
            return digit == '1' || digit == '3';
        }
        return digit == '1' || digit == '2' || digit == '3';
    }
}
