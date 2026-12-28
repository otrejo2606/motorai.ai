package ai.motoria.messaging.service;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Answers collected by the assistant in the current flow, kept in {@code conversation.bot_data} as a query string. */
final class BotData {

    private BotData() {
    }

    static Map<String, String> read(String value) {
        Map<String, String> data = new LinkedHashMap<>();
        if (value == null || value.isBlank()) {
            return data;
        }
        for (String pair : value.split("&")) {
            int equals = pair.indexOf('=');
            if (equals > 0) {
                data.put(URLDecoder.decode(pair.substring(0, equals), StandardCharsets.UTF_8),
                        URLDecoder.decode(pair.substring(equals + 1), StandardCharsets.UTF_8));
            }
        }
        return data;
    }

    static String write(Map<String, String> data) {
        StringBuilder value = new StringBuilder();
        data.forEach((key, item) -> {
            if (item == null) {
                return;
            }
            if (!value.isEmpty()) {
                value.append('&');
            }
            value.append(URLEncoder.encode(key, StandardCharsets.UTF_8)).append('=')
                    .append(URLEncoder.encode(item, StandardCharsets.UTF_8));
        });
        return value.isEmpty() ? null : value.toString();
    }
}
