package ai.motoria.coverage.domain;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * Codes shared with the partner and by WhatsApp (design D2 and D4): «MOT-XXXXX» for a request and «MOT-A-XXXXX» for a
 * claim, five characters without the ones that are easy to confuse (0/O, 1/I/L). Uniqueness is enforced by the database.
 */
public final class CoverageCodes {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final Pattern REQUEST = Pattern.compile("^MOT-[" + ALPHABET + "]{5}$");
    public static final Pattern CLAIM = Pattern.compile("^MOT-A-[" + ALPHABET + "]{5}$");
    /** Online insurance quote (design D14): «MOT-C-XXXXX». */
    public static final Pattern QUOTE = Pattern.compile("^MOT-C-[" + ALPHABET + "]{5}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private CoverageCodes() {
    }

    /**
     * Always with at least one letter: «MOT-» followed only by digits is the code of a listing (add-plan-maestro-comercial
     * D1), so the WhatsApp assistant never confuses them.
     */
    public static String nextRequest() {
        String code = random();
        while (code.chars().allMatch(Character::isDigit)) {
            code = random();
        }
        return "MOT-" + code;
    }

    public static String nextQuote() {
        return "MOT-C-" + random();
    }

    public static String nextClaim() {
        return "MOT-A-" + random();
    }

    private static String random() {
        StringBuilder code = new StringBuilder();
        for (int index = 0; index < 5; index++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
