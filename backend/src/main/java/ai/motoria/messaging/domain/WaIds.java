package ai.motoria.messaging.domain;

/**
 * WhatsApp ids are the phone number in international form, digits only (as Meta sends them in {@code from}). A local
 * number of 8 digits gets the default country code (506 for Costa Rica).
 */
public final class WaIds {

    private WaIds() {
    }

    /** Digits only, with the country code; null when the value cannot be a phone number. */
    public static String normalize(String value, String defaultCountryCode) {
        if (value == null) {
            return null;
        }
        String digits = value.replaceAll("\\D", "");
        if (digits.length() == 8 && defaultCountryCode != null && !defaultCountryCode.isBlank()) {
            digits = defaultCountryCode.replaceAll("\\D", "") + digits;
        }
        return digits.length() >= 8 && digits.length() <= 20 ? digits : null;
    }

    /** Same person when the last 8 digits match (the local number in Costa Rica). */
    public static boolean samePhone(String left, String right) {
        String a = left == null ? "" : left.replaceAll("\\D", "");
        String b = right == null ? "" : right.replaceAll("\\D", "");
        if (a.length() < 8 || b.length() < 8) {
            return false;
        }
        return a.substring(a.length() - 8).equals(b.substring(b.length() - 8));
    }

    /** For lists: only the last four digits are shown in full. */
    public static String masked(String waId) {
        if (waId == null || waId.length() <= 4) {
            return waId;
        }
        return "•".repeat(Math.max(0, waId.length() - 4)) + waId.substring(waId.length() - 4);
    }
}
