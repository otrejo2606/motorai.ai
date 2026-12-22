package ai.motoria.vehicle.integration;

import ai.motoria.vehicle.domain.RegistryExtraKey;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Lenient reading of the optional data of the Credid vehicle report that the «Informe Motoria» shows
 * (add-informe-vehiculo, design D3): number of transfers, registration date, collision annotation and annotations.
 * Motoria does NOT know whether Credid delivers them nor under which name, so nothing is assumed: each one is read from
 * the dotted path configured for it inside "Dato" (like the fiscal value, see {@link FiscalValueReader}); a blank path
 * means the datum is not read. The value is kept as text, as received: a scalar as is, a list as its elements joined
 * with "; " (an object of the list as "name: value" pairs). Nothing is classified nor interpreted here.
 */
public final class RegistryExtrasReader {

    public static final int MAX_LENGTH = 1000;

    private RegistryExtrasReader() {
    }

    /**
     * @param data  the "Dato" object of the answer
     * @param paths configured dotted path of each datum; missing or blank: not read
     */
    public static Map<RegistryExtraKey, String> read(JsonNode data, Map<RegistryExtraKey, String> paths) {
        Map<RegistryExtraKey, String> extras = new EnumMap<>(RegistryExtraKey.class);
        if (data == null || paths == null) {
            return extras;
        }
        paths.forEach((key, path) -> {
            String value = text(resolve(data, path));
            if (value != null) {
                extras.put(key, value.length() <= MAX_LENGTH ? value : value.substring(0, MAX_LENGTH));
            }
        });
        return extras;
    }

    private static JsonNode resolve(JsonNode data, String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        JsonNode node = data;
        for (String part : path.trim().split("\\.")) {
            if (part.isBlank()) {
                return null;
            }
            node = node.path(part.trim());
        }
        return node;
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isArray()) {
            List<String> parts = new ArrayList<>();
            for (JsonNode element : node) {
                String part = element.isObject() ? pairs(element) : scalar(element);
                if (part != null) {
                    parts.add(part);
                }
            }
            return parts.isEmpty() ? null : String.join("; ", parts);
        }
        return node.isObject() ? pairs(node) : scalar(node);
    }

    private static String pairs(JsonNode object) {
        List<String> parts = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> fields = object.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String value = scalar(field.getValue());
            if (value != null) {
                parts.add(field.getKey() + ": " + value);
            }
        }
        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private static String scalar(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || node.isContainerNode()) {
            return null;
        }
        String value = node.isNumber() && !node.isIntegralNumber()
                ? node.decimalValue().stripTrailingZeros().toPlainString()
                : node.asText();
        return value == null || value.isBlank() ? null : value.trim();
    }
}
