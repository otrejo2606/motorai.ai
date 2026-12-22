package ai.motoria.common.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Metric size of a passenger or light-truck tire (add-marketplace-accesorios): section width in mm, aspect ratio (profile)
 * in percent and rim diameter in inches, e.g. 225/55 R18. Shared by «Mi Garaje» (the size of a car) and the tire
 * marketplace. {@link #code()} is the canonical form stored and used in URLs ({@code 225/55R18}).
 */
public record TireSize(int width, int profile, int rim) {

    public static final int MIN_WIDTH = 125;
    public static final int MAX_WIDTH = 355;
    public static final int MIN_PROFILE = 25;
    public static final int MAX_PROFILE = 85;
    public static final int MIN_RIM = 12;
    public static final int MAX_RIM = 24;

    private static final Pattern TEXT = Pattern.compile("^\\s*(?:P|LT)?\\s*(\\d{3})\\s*[/-]\\s*(\\d{2})\\s*Z?R?\\s*-?\\s*(\\d{2})\\s*$");

    public TireSize {
        if (!valid(width, profile, rim)) {
            throw new IllegalArgumentException("Invalid tire size");
        }
    }

    public static boolean valid(int width, int profile, int rim) {
        return width >= MIN_WIDTH && width <= MAX_WIDTH && width % 5 == 0
                && profile >= MIN_PROFILE && profile <= MAX_PROFILE && profile % 5 == 0
                && rim >= MIN_RIM && rim <= MAX_RIM;
    }

    /** Reads «225/55R18», «225/55 R18», «P225/55R18» or «225-55-18»; empty when it is not a valid size. */
    public static Optional<TireSize> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        Matcher matcher = TEXT.matcher(value.toUpperCase(Locale.ROOT));
        if (!matcher.matches()) {
            return Optional.empty();
        }
        int width = Integer.parseInt(matcher.group(1));
        int profile = Integer.parseInt(matcher.group(2));
        int rim = Integer.parseInt(matcher.group(3));
        return valid(width, profile, rim) ? Optional.of(new TireSize(width, profile, rim)) : Optional.empty();
    }

    /** Canonical form: 225/55R18. */
    public String code() {
        return width + "/" + profile + "R" + rim;
    }

    /** As printed on the sidewall and shown to people: 225/55 R18. */
    public String label() {
        return width + "/" + profile + " R" + rim;
    }
}
