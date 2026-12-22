package ai.motoria.payment.integration.cybersource;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads a form body into a map, for tests that sign or verify directly. */
final class SecureAcceptanceResponseTestAccess {

    private SecureAcceptanceResponseTestAccess() {
    }

    static Map<String, String> fields(String body) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String pair : body.split("&")) {
            int equals = pair.indexOf('=');
            fields.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                    URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
        }
        return fields;
    }

    /** Signs the given fields (all of them, in order) with a secret and returns the form body. */
    static String signedBody(Map<String, String> fields, String secret) {
        Map<String, String> copy = new LinkedHashMap<>(fields);
        String names = String.join(",", copy.keySet()) + ",signed_field_names";
        copy.put("signed_field_names", names);
        copy.put("signature", SecureAcceptanceSignature.sign(copy, names, secret));
        StringBuilder body = new StringBuilder();
        copy.forEach((name, value) -> {
            if (body.length() > 0) {
                body.append('&');
            }
            body.append(java.net.URLEncoder.encode(name, StandardCharsets.UTF_8)).append('=')
                    .append(java.net.URLEncoder.encode(value, StandardCharsets.UTF_8));
        });
        return body.toString();
    }
}
