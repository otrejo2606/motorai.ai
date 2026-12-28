package ai.motoria.common.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: the size as written on the sidewall, in the URL and in «Mi Garaje». */
class TireSizeTest {

    @Test
    void readsTheUsualForms() {
        for (String text : new String[] {"225/55R18", "225/55 R18", "p225/55r18", "225-55-18", " 225/55 ZR 18 "}) {
            TireSize size = TireSize.parse(text).orElseThrow();
            assertEquals("225/55R18", size.code());
            assertEquals("225/55 R18", size.label());
        }
    }

    @Test
    void rejectsImpossibleSizes() {
        assertTrue(TireSize.parse("227/55R18").isEmpty());
        assertTrue(TireSize.parse("225/57R18").isEmpty());
        assertTrue(TireSize.parse("225/55R30").isEmpty());
        assertTrue(TireSize.parse("abc").isEmpty());
        assertTrue(TireSize.parse(null).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new TireSize(100, 55, 18));
    }
}
