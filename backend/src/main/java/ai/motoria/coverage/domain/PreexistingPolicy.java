package ai.motoria.coverage.domain;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The sale inspection fixes the state of the vehicle at delivery (design D4). Its failures are written as
 * {@code CATEGORY:ITEM} (for example {@code ENGINE:ENGINE_LEAKS}); a claim on a component whose category had a recorded
 * failure is preexisting and goes on only with the provider's written authorization.
 */
public final class PreexistingPolicy {

    public static final int MAX = 500;

    public record Failure(String category, String item) {
    }

    private PreexistingPolicy() {
    }

    public static String format(List<Failure> failures) {
        if (failures == null || failures.isEmpty()) {
            return null;
        }
        Set<String> parts = new LinkedHashSet<>();
        for (Failure failure : failures) {
            parts.add(failure.category().toUpperCase(Locale.ROOT) + ":" + failure.item().toUpperCase(Locale.ROOT));
        }
        String joined = String.join(",", parts);
        return joined.length() > MAX ? joined.substring(0, joined.lastIndexOf(',', MAX)) : joined;
    }

    public static List<Failure> parse(String recorded) {
        List<Failure> failures = new ArrayList<>();
        if (recorded == null || recorded.isBlank()) {
            return failures;
        }
        for (String part : recorded.split(",")) {
            String[] pieces = part.strip().split(":", 2);
            if (pieces.length == 2) {
                failures.add(new Failure(pieces[0], pieces[1]));
            }
        }
        return failures;
    }

    public static boolean isPreexisting(String recorded, ClaimComponent component) {
        if (component == null) {
            return false;
        }
        return parse(recorded).stream().anyMatch(failure -> failure.category().equals(component.name()));
    }
}
