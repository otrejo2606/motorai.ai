package ai.motoria.payment.integration.cybersource;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Authentication headers of the CyberSource REST API with the merchant's shared secret key pair, JDK only. Source:
 * «Getting Started with REST» (platform/developer/all/rest/rest-getting-started):
 * <ul>
 *   <li>{@link #jwt}: «Construct Messages Using JSON Web Tokens» with a shared secret (HS256, {@code v-c-jwt-version}
 *       2). CyberSource recommends JWT for new integrations; message-level encryption is optional for the endpoints
 *       used here (API reference) and is not implemented yet.</li>
 *   <li>{@link #httpSignature}: «Construct Messages Using HTTP Signature Security», marked by CyberSource as
 *       deprecated in March 2027. Kept for accounts that still use it.</li>
 * </ul>
 */
public final class CybersourceRestAuth {

    static final DateTimeFormatter RFC_1123 = DateTimeFormatter.RFC_1123_DATE_TIME.withZone(ZoneOffset.UTC)
            .withLocale(Locale.US);

    private CybersourceRestAuth() {
    }

    /** {@code SHA-256=} + Base64 of the SHA-256 of the body (HTTP signature «digest» header). */
    public static String httpSignatureDigest(byte[] body) {
        return "SHA-256=" + sha256Base64(body);
    }

    public static String sha256Base64(byte[] body) {
        try {
            return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("SHA-256 not available", exception);
        }
    }

    /**
     * The validation string of an HTTP signature: one {@code name: value} per line, in the order of the
     * {@code headers} parameter, as in the guide's example ({@code host}, {@code date}, {@code request-target},
     * {@code digest} only with a body, {@code v-c-merchant-id}).
     */
    public static String httpSignatureString(String host, String date, String method, String pathAndQuery,
                                             String digest, String merchantId) {
        StringBuilder text = new StringBuilder();
        text.append("host: ").append(host).append('\n');
        text.append("date: ").append(date).append('\n');
        text.append("request-target: ").append(method.toLowerCase(Locale.ROOT)).append(' ').append(pathAndQuery)
                .append('\n');
        if (digest != null) {
            text.append("digest: ").append(digest).append('\n');
        }
        text.append("v-c-merchant-id: ").append(merchantId);
        return text.toString();
    }

    /** Headers of an HTTP-signature request: v-c-merchant-id, v-c-date, digest (with a body) and signature. */
    public static Map<String, String> httpSignature(String method, String host, String pathAndQuery, byte[] body,
                                                    String merchantId, String keyId, String base64Secret,
                                                    Instant now) {
        String date = RFC_1123.format(now);
        String digest = body == null || body.length == 0 ? null : httpSignatureDigest(body);
        String signed = httpSignatureString(host, date, method, pathAndQuery, digest, merchantId);
        String signature = Base64.getEncoder().encodeToString(hmac(Base64.getDecoder().decode(base64Secret),
                signed.getBytes(StandardCharsets.UTF_8)));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("v-c-merchant-id", merchantId);
        headers.put("v-c-date", date);
        if (digest != null) {
            headers.put("digest", digest);
        }
        headers.put("signature", "keyid=\"" + keyId + "\", algorithm=\"HmacSHA256\", headers=\"host date "
                + "request-target" + (digest == null ? "" : " digest") + " v-c-merchant-id\", signature=\""
                + signature + "\"");
        return headers;
    }

    /** The JWS claims of a request, in a fixed order (the guide's example order). */
    public static String jwtClaims(String method, String host, String path, byte[] body, String merchantId,
                                   Instant now, UUID jti) {
        long iat = now.getEpochSecond();
        StringBuilder json = new StringBuilder("{");
        if (body != null && body.length > 0) {
            json.append("\"digest\":\"").append(sha256Base64(body)).append("\",\"digestAlgorithm\":\"SHA-256\",");
        }
        // exp may not be more than two minutes after iat.
        json.append("\"iat\":").append(iat).append(",\"exp\":").append(iat + 60)
                .append(",\"request-method\":\"").append(method.toLowerCase(Locale.ROOT))
                .append("\",\"request-resource-path\":\"").append(escape(path))
                .append("\",\"request-host\":\"").append(escape(host))
                .append("\",\"iss\":\"").append(escape(merchantId))
                .append("\",\"jti\":\"").append(jti)
                .append("\",\"v-c-jwt-version\":\"2\",\"v-c-merchant-id\":\"").append(escape(merchantId))
                .append("\"}");
        return json.toString();
    }

    /** A compact JWS (HS256) for the {@code Authorization: Bearer} header. */
    public static String jwt(String method, String host, String path, byte[] body, String merchantId, String keyId,
                             String base64Secret, Instant now, UUID jti) {
        Base64.Encoder url = Base64.getUrlEncoder().withoutPadding();
        String header = "{\"alg\":\"HS256\",\"typ\":\"JWT\",\"kid\":\"" + escape(keyId) + "\"}";
        String input = url.encodeToString(header.getBytes(StandardCharsets.UTF_8)) + "."
                + url.encodeToString(jwtClaims(method, host, path, body, merchantId, now, jti)
                .getBytes(StandardCharsets.UTF_8));
        byte[] signature = hmac(Base64.getDecoder().decode(base64Secret), input.getBytes(StandardCharsets.US_ASCII));
        return input + "." + url.encodeToString(signature);
    }

    static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("HMAC-SHA256 not available", exception);
        }
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
