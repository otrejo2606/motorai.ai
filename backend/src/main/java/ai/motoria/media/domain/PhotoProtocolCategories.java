package ai.motoria.media.domain;

import java.util.Locale;
import java.util.Set;

/**
 * Kinds of vehicle with their own photo protocol (add-motos-cuadraciclos; RV in add-casas-rodantes). The media module does not depend on the
 * listing module: the listing sends the family name of its category.
 */
public final class PhotoProtocolCategories {

    public static final String CAR = "CAR";
    public static final Set<String> ALL = Set.of(CAR, "MOTORCYCLE", "ATV", "RV");

    private PhotoProtocolCategories() {
    }

    /** Null or blank means CAR; an unknown value gives null. */
    public static String normalize(String category) {
        if (category == null || category.isBlank()) {
            return CAR;
        }
        String value = category.trim().toUpperCase(Locale.ROOT);
        return ALL.contains(value) ? value : null;
    }
}
