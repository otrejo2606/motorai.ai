package ai.motoria.financing.domain;

import java.security.SecureRandom;

/**
 * «MOT-XXXXX» code of a credit request (Plan maestro «Cómo cobrar por cada solicitud»: one MOT code per product,
 * reconciled monthly). Same alphabet as the partner requests of coverage, which reuse it for the mirror of the
 * request, and always with a letter so it is never confused with the code of a listing.
 */
public final class MotCode {

    static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();

    private MotCode() {
    }

    public static String next() {
        String code;
        do {
            StringBuilder builder = new StringBuilder();
            for (int index = 0; index < 5; index++) {
                builder.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
            }
            code = builder.toString();
        } while (code.chars().allMatch(Character::isDigit));
        return "MOT-" + code;
    }
}
