package ai.motoria.media.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** add-motos-cuadraciclos and add-casas-rodantes: kinds of vehicle with their own photo protocol. */
class PhotoProtocolCategoriesTest {

    @Test
    void blankIsTheCarProtocolAndKnownKindsAreNormalized() {
        assertEquals("CAR", PhotoProtocolCategories.normalize(null));
        assertEquals("CAR", PhotoProtocolCategories.normalize(" "));
        assertEquals("ATV", PhotoProtocolCategories.normalize("atv"));
        assertEquals("RV", PhotoProtocolCategories.normalize(" rv "));
        assertNull(PhotoProtocolCategories.normalize("TRUCK"));
    }
}
