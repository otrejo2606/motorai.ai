package ai.motoria.inspection.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Optional;

/**
 * Rating of a defect on the TIVE card of DEKRA (add-lectura-tive-dekra, design D3): LEVE, GRAVE or MUY GRAVE (also
 * printed as "peligroso"). What each rating does in Motoria is configurable (TiveSettings).
 */
public enum TiveRating {
    LEVE,
    GRAVE,
    MUY_GRAVE;

    /** Tolerant reading: upper or lower case, accents, "muy grave", "MUY-GRAVE", "peligroso", OCR "LEUE". */
    public static Optional<TiveRating> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String text = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replaceAll("[^A-Z]+", " ").trim();
        if (text.isEmpty()) {
            return Optional.empty();
        }
        if (text.contains("MUY GRAVE") || text.equals("MUYGRAVE") || text.contains("PELIGROS")) {
            return Optional.of(MUY_GRAVE);
        }
        if (text.contains("GRAVE")) {
            return Optional.of(GRAVE);
        }
        if (text.contains("LEVE") || text.contains("LEUE") || text.equals("LEV")) {
            return Optional.of(LEVE);
        }
        return Optional.empty();
    }

    /** Words of the rating as the card prints them. */
    public String printed() {
        return this == MUY_GRAVE ? "MUY GRAVE" : name();
    }
}
