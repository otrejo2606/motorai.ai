package ai.motoria.coverage.domain;

import java.util.Locale;
import java.util.Set;

/**
 * Component of a claim. The names match the categories of the inspection checklist, so a failure the sale inspection
 * recorded on the same component marks the claim as preexisting (design D4).
 */
public enum ClaimComponent {
    ENGINE,
    TRANSMISSION,
    BRAKES,
    SUSPENSION,
    ELECTRICAL,
    COOLING,
    OTHER;

    /** Engine and transmission: what the basic included warranty covers (design D11). */
    public static final Set<ClaimComponent> POWERTRAIN = Set.of(ENGINE, TRANSMISSION);

    public static ClaimComponent parse(String value) {
        return value == null ? null : valueOf(value.strip().toUpperCase(Locale.ROOT));
    }
}
