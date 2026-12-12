package ai.motoria.catalog.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * add-catalogo-vehiculos (design D7): checks of a version, the same limits as the CHECK constraints of V41. Written,
 * not run.
 */
class CatalogVersionRulesTest {

    private static CatalogVersionRules.Draft draft(String name, Integer from, Integer to, String fuel, Integer doors) {
        return CatalogVersionRules.normalize(new CatalogVersionRules.Draft(" TOYOTA.COROLLA ", name, from, to,
                " sedan ", fuel, 1800, "fwd", "cvt", doors));
    }

    @Test
    void aGoodDraftHasNoProblemAndAStableCode() {
        CatalogVersionRules.Draft draft = draft("XEi 1.8", 2020, 2024, "gasolina", 4);
        assertTrue(CatalogVersionRules.check(draft).isEmpty());
        assertEquals("TOYOTA.COROLLA", draft.modelCode());
        assertEquals("SEDAN", draft.bodyType());
        assertEquals("GASOLINA", draft.fuelType());
        assertEquals("TOYOTA.COROLLA.2020.XEI-1-8", CatalogVersionRules.codeOf(draft));
    }

    @Test
    void everyBadFieldIsReported() {
        List<CatalogVersionRules.Problem> problems = CatalogVersionRules.check(draft("--", 2024, 2020, "NUCLEAR", 12));
        List<String> fields = problems.stream().map(CatalogVersionRules.Problem::field).toList();
        assertEquals(List.of("name", "year_to", "fuel_type", "doors"), fields);
    }

    @Test
    void aMissingYearHasNoCode() {
        CatalogVersionRules.Draft draft = draft("XEi", null, null, null, null);
        assertEquals(List.of("year_from"),
                CatalogVersionRules.check(draft).stream().map(CatalogVersionRules.Problem::field).toList());
        assertNull(CatalogVersionRules.codeOf(draft));
    }
}
