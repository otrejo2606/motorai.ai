package ai.motoria.coverage.domain;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Coverages the client can ask for in an online quote (design D14). */
public enum InsuranceCoverage {
    /** Responsabilidad civil (daños a terceros, personas y bienes). */
    CIVIL_LIABILITY,
    /** Daños propios / colisión y vuelco. */
    OWN_DAMAGE,
    /** Robo total o parcial. */
    THEFT,
    /** Asistencia en carretera (grúa, batería, llanta, cerrajería). */
    ROADSIDE;

    public static String format(Set<InsuranceCoverage> coverages) {
        return coverages.stream().sorted().map(Enum::name).collect(Collectors.joining(","));
    }

    public static Set<InsuranceCoverage> parse(String value) {
        Set<InsuranceCoverage> result = EnumSet.noneOf(InsuranceCoverage.class);
        if (value == null || value.isBlank()) {
            return result;
        }
        Arrays.stream(value.split(",")).map(String::strip).filter(item -> !item.isEmpty()).forEach(item -> {
            try {
                result.add(valueOf(item.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                // unknown codes from an external source are dropped
            }
        });
        return result;
    }
}
