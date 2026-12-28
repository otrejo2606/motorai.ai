package ai.motoria.verification.domain;

import java.security.SecureRandom;
import java.util.regex.Pattern;

/**
 * Order codes «VER-XXXXX» (add-orden-verificacion, design D3): five characters from an alphabet without the ones that
 * are easy to confuse (0/O, 1/I/L). Uniqueness is enforced by the database; the service retries on a collision.
 */
public final class VerificationCodes {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    public static final Pattern FORMAT = Pattern.compile("^VER-[" + ALPHABET + "]{5}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private VerificationCodes() {
    }

    public static String next() {
        StringBuilder code = new StringBuilder("VER-");
        for (int index = 0; index < 5; index++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
