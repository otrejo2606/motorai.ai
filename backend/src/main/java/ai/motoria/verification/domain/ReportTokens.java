package ai.motoria.verification.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Share links of a delivered report (add-orden-verificacion, design D5): 32 random bytes (256 bits) in base64url. Only
 * the SHA-256 of the token is stored, so a copy of the database does not open the reports; a new link replaces the
 * previous one.
 */
public final class ReportTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final java.util.regex.Pattern FORMAT = java.util.regex.Pattern.compile("^[A-Za-z0-9_-]{43}$");

    private ReportTokens() {
    }

    public static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Shape check before touching the database. */
    public static boolean wellFormed(String token) {
        return token != null && FORMAT.matcher(token).matches();
    }

    public static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
