package ai.motoria.bluebook.service;

import ai.motoria.bluebook.exception.BluebookErrorCodes;
import ai.motoria.common.exception.InvalidRequestException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Make and model of a query of the guide (add-bluebook) as the keys the listings are grouped by: the catalog codes in
 * upper case (TOYOTA, TOYOTA.HILUX). The model is accepted as the full code or as its own part (hilux), which is how
 * the portal writes it in its paths.
 */
public record BluebookKeys(String makeKey, String modelKey) {

    static final Pattern PART = Pattern.compile("[A-Z0-9]+(?:-[A-Z0-9]+)*");
    static final int MAX = 100;

    public static BluebookKeys of(String make, String model) {
        String makeKey = part(make);
        String raw = model == null ? "" : model.trim().toUpperCase(Locale.ROOT);
        String prefix = makeKey + ".";
        String modelPart = part(raw.startsWith(prefix) ? raw.substring(prefix.length()) : raw);
        return new BluebookKeys(makeKey, prefix + modelPart);
    }

    public String modelPart() {
        return modelKey.substring(makeKey.length() + 1);
    }

    /** Text to look a reference price up by, when no listing says how the brand or the model is written. */
    public static String words(String part) {
        return part.replace('-', ' ');
    }

    private static String part(String value) {
        String part = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (part.isEmpty() || part.length() > MAX || !PART.matcher(part).matches()) {
            throw new InvalidRequestException(BluebookErrorCodes.BLUEBOOK_QUERY_INVALID,
                    "The make and the model are required: letters, digits and hyphens");
        }
        return part;
    }
}
