package ai.motoria.financing.domain;

/**
 * A valid Costa Rican phone for a qualified request (add-estudio-crediticio D9): eight digits, optionally after the
 * country code 506, starting with 2 (fixed line), 4 (fixed services), or 5, 6, 7 or 8 (mobile). Spaces, dashes and the
 * plus sign are ignored. Short codes, 800 and 900 numbers and other countries do not qualify.
 */
public final class CostaRicaPhone {

    private CostaRicaPhone() {
    }

    public static boolean isValid(String phone) {
        if (phone == null || phone.isBlank() || !phone.matches("[\\d\\s()+\\-.]+")) {
            return false;
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() == 11 && digits.startsWith("506")) {
            digits = digits.substring(3);
        }
        return digits.length() == 8 && "245678".indexOf(digits.charAt(0)) >= 0;
    }
}
