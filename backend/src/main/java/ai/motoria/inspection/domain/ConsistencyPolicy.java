package ai.motoria.inspection.domain;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Consistency of what the photos show with the registry (base requirement "Consistencia con el registro", F2 design
 * D6). VIN and plate are compared without spaces or dashes; colors are compared by family, from the registry text
 * (Spanish or English) and the family code read by the model.
 */
public final class ConsistencyPolicy {

    private static final Map<String, List<String>> COLOR_KEYWORDS = new LinkedHashMap<>();
    private static final Set<Set<String>> COMPATIBLE_FAMILIES = Set.of(Set.of("GRAY", "SILVER"), Set.of("BEIGE", "GOLD"));

    static {
        COLOR_KEYWORDS.put("WHITE", List.of("BLANCO", "BLANCA", "WHITE", "PERLA", "PEARL"));
        COLOR_KEYWORDS.put("BLACK", List.of("NEGRO", "NEGRA", "BLACK"));
        COLOR_KEYWORDS.put("GRAY", List.of("GRIS", "GRAY", "GREY", "GRAFITO", "PLOMO"));
        COLOR_KEYWORDS.put("SILVER", List.of("PLATA", "PLATEADO", "PLATEADA", "SILVER"));
        COLOR_KEYWORDS.put("RED", List.of("ROJO", "ROJA", "RED", "VINO", "CORINTO", "GUINDA"));
        COLOR_KEYWORDS.put("BLUE", List.of("AZUL", "BLUE", "CELESTE"));
        COLOR_KEYWORDS.put("GREEN", List.of("VERDE", "GREEN"));
        COLOR_KEYWORDS.put("YELLOW", List.of("AMARILLO", "AMARILLA", "YELLOW"));
        COLOR_KEYWORDS.put("ORANGE", List.of("ANARANJADO", "ANARANJADA", "NARANJA", "ORANGE"));
        COLOR_KEYWORDS.put("BROWN", List.of("CAFE", "MARRON", "BROWN", "CHOCOLATE"));
        COLOR_KEYWORDS.put("BEIGE", List.of("BEIGE", "CREMA", "ARENA", "CHAMPAN", "CHAMPAGNE"));
        COLOR_KEYWORDS.put("GOLD", List.of("DORADO", "DORADA", "ORO", "GOLD"));
        COLOR_KEYWORDS.put("PURPLE", List.of("MORADO", "MORADA", "VIOLETA", "LILA", "PURPLE"));
    }

    private ConsistencyPolicy() {
    }

    /**
     * VIN or plate: UNKNOWN without registry value, UNREADABLE without a confident reading.
     *
     * @param confidence null for a value typed by the analyst (trusted)
     */
    public static MatchResult compareIdentifier(String observed, Double confidence, String registryValue,
                                                double minConfidence) {
        String registry = normalize(registryValue);
        if (registry.isEmpty()) {
            return MatchResult.UNKNOWN;
        }
        String read = normalize(observed);
        if (read.isEmpty() || (confidence != null && confidence < minConfidence)) {
            return MatchResult.UNREADABLE;
        }
        return read.equals(registry) ? MatchResult.MATCH : MatchResult.MISMATCH;
    }

    /**
     * @param observedFamily family code read by the model (WHITE, BLACK, ...) or typed by the analyst
     * @param registryText   color as written in the registry (for example "BLANCO PERLA")
     */
    public static MatchResult compareColor(String observedFamily, Double confidence, String registryText,
                                           double minConfidence) {
        Optional<String> registry = familyOf(registryText);
        if (registry.isEmpty()) {
            return MatchResult.UNKNOWN;
        }
        Optional<String> observed = familyOf(observedFamily);
        if (observed.isEmpty() || "OTHER".equals(observed.get()) || (confidence != null && confidence < minConfidence)) {
            return MatchResult.UNREADABLE;
        }
        if (observed.get().equals(registry.get())
                || COMPATIBLE_FAMILIES.contains(Set.of(observed.get(), registry.get()))) {
            return MatchResult.MATCH;
        }
        return MatchResult.MISMATCH;
    }

    /**
     * Family of a color text or code: the first word that belongs to a family.
     */
    public static Optional<String> familyOf(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String plain = Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("[^A-Za-z ]", "")
                .toUpperCase(Locale.ROOT);
        for (String word : plain.split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            if (COLOR_KEYWORDS.containsKey(word) || "OTHER".equals(word)) {
                return Optional.of(word);
            }
            for (Map.Entry<String, List<String>> family : COLOR_KEYWORDS.entrySet()) {
                if (family.getValue().contains(word)) {
                    return Optional.of(family.getKey());
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Upper case, letters and digits only.
     */
    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (char character : value.toUpperCase(Locale.ROOT).toCharArray()) {
            if ((character >= 'A' && character <= 'Z') || (character >= '0' && character <= '9')) {
                builder.append(character);
            }
        }
        return builder.toString();
    }
}
