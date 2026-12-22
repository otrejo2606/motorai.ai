package ai.motoria.payment.integration.cybersource;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Secure Acceptance signature: HMAC-SHA256 with the profile's secret key over the fields named in
 * {@code signed_field_names}, in that order, as {@code name=value} joined by commas, Base64-encoded. The same rule
 * signs the request (Motoria) and the response (CyberSource). Source: Secure Acceptance Hosted Checkout guide,
 * «Required Signed Fields», «Security Keys» and «Scripting Language Samples» (security script).
 */
public final class SecureAcceptanceSignature {

    private SecureAcceptanceSignature() {
    }

    /** The string that is signed. A field listed but absent is signed as empty, as the sample scripts do. */
    public static String dataToSign(Map<String, String> fields, String signedFieldNames) {
        List<String> parts = new ArrayList<>();
        for (String name : signedFieldNames.split(",")) {
            String value = fields.get(name);
            parts.add(name + "=" + (value == null ? "" : value));
        }
        return String.join(",", parts);
    }

    public static String sign(Map<String, String> fields, String signedFieldNames, String secretKey) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(dataToSign(fields, signedFieldNames).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 not available", exception);
        }
    }

    /** Constant-time comparison of the signature a response carries with the one computed here. */
    public static boolean verify(Map<String, String> fields, String secretKey) {
        String names = fields.get("signed_field_names");
        String provided = fields.get("signature");
        if (names == null || names.isBlank() || provided == null || provided.isBlank()) {
            return false;
        }
        byte[] expected = sign(fields, names, secretKey).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, provided.trim().getBytes(StandardCharsets.US_ASCII));
    }
}
