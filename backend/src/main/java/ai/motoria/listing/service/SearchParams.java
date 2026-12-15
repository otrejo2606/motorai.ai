package ai.motoria.listing.service;

import ai.motoria.listing.dto.ListingSearchRequest;
import jakarta.ws.rs.QueryParam;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/**
 * The public search parameters as a map, both ways (add-captacion-mercado D4): a saved search keeps exactly the
 * parameters of {@code GET /listings} (sort and paging excluded) and runs them through the same parser.
 */
public final class SearchParams {

    static final int MAX_VALUES = 40;
    static final int MAX_VALUE_LENGTH = 160;

    private static final Map<String, Field> FIELDS = new LinkedHashMap<>();

    static {
        for (Field field : ListingSearchRequest.class.getFields()) {
            QueryParam param = field.getAnnotation(QueryParam.class);
            if (param == null || Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            String name = param.value();
            if (name.equals("sort") || name.equals("page") || name.equals("size")) {
                continue;
            }
            FIELDS.put(name, field);
        }
    }

    private SearchParams() {
    }

    /**
     * @throws IllegalArgumentException with the offending parameter when a name is unknown or a value is too long
     */
    public static ListingSearchRequest toRequest(Map<String, List<String>> params) {
        ListingSearchRequest request = new ListingSearchRequest();
        request.sort = "NEWEST";
        request.page = 0;
        request.size = 20;
        if (params == null) {
            return request;
        }
        for (Map.Entry<String, List<String>> entry : params.entrySet()) {
            Field field = FIELDS.get(entry.getKey());
            if (field == null) {
                throw new IllegalArgumentException(entry.getKey());
            }
            List<String> values = entry.getValue() == null ? List.of() : entry.getValue().stream()
                    .filter(value -> value != null && !value.isBlank()).map(String::trim).toList();
            if (values.size() > MAX_VALUES || values.stream().anyMatch(value -> value.length() > MAX_VALUE_LENGTH)) {
                throw new IllegalArgumentException(entry.getKey());
            }
            if (values.isEmpty()) {
                continue;
            }
            try {
                if (List.class.isAssignableFrom(field.getType())) {
                    field.set(request, new ArrayList<>(values));
                } else if (values.size() == 1) {
                    field.set(request, values.get(0));
                } else {
                    throw new IllegalArgumentException(entry.getKey());
                }
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException(exception);
            }
        }
        return request;
    }

    /** Only the parameters with values, in a stable order. */
    public static Map<String, List<String>> normalize(Map<String, List<String>> params) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (String name : FIELDS.keySet()) {
            List<String> values = params == null ? null : params.get(name);
            if (values == null) {
                continue;
            }
            List<String> clean = values.stream().filter(value -> value != null && !value.isBlank()).map(String::trim)
                    .toList();
            if (!clean.isEmpty()) {
                result.put(name, clean);
            }
        }
        return result;
    }

    /** {@code brand=Toyota&maxPrice=9000000} for the link to the search page. */
    public static String queryString(Map<String, List<String>> params) {
        StringJoiner joiner = new StringJoiner("&");
        params.forEach((name, values) -> values.forEach(value ->
                joiner.add(name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8))));
        return joiner.toString();
    }
}
