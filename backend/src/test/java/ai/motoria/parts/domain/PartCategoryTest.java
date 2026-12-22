package ai.motoria.parts.domain;

import ai.motoria.parts.service.CategoryDirectory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: categories with their own attribute schema, conditions and TIVE words. */
class PartCategoryTest {

    static final List<AttributeDef> BATTERY = List.of(
            new AttributeDef("bciGroup", "Grupo BCI", "BCI group", "ENUM", true, List.of("24F", "35", "NS60"), null,
                    null, null, true),
            new AttributeDef("cca", "CCA", "CCA", "INTEGER", true, null, 200.0, 1500.0, "A", false),
            new AttributeDef("agm", "AGM", "AGM", "BOOLEAN", false, null, null, null, null, true));

    static PartCategory category(String code, String parent, List<AttributeDef> schema, List<String> conditions,
                                 BigDecimal pct, String tive) {
        return PartCategory.create(code, new PartCategory.Data(parent, code, code, "tire", 10, true, true, false,
                conditions, pct, schema, tive));
    }

    @Test
    void attributeValuesAreCheckedAndNormalized() {
        Map<String, String> clean = PartCategory.checkValues(BATTERY, Map.of("bciGroup", "24f", "cca", "650",
                "agm", "sí"));
        assertEquals("24F", clean.get("bciGroup"));
        assertEquals("650", clean.get("cca"));
        assertEquals("true", clean.get("agm"));
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkValues(BATTERY, Map.of("cca", "650")),
                "the BCI group is required");
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkValues(BATTERY,
                Map.of("bciGroup", "35", "cca", "99")), "below the minimum");
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkValues(BATTERY,
                Map.of("bciGroup", "35", "cca", "650.5")), "not an integer");
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkValues(BATTERY,
                Map.of("bciGroup", "35", "cca", "650", "color", "rojo")), "unknown attribute");
    }

    @Test
    void aSchemaNeedsValidKeysTypesAndOptions() {
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkSchema(List.of(
                new AttributeDef("bad key", "x", "x", "TEXT", false, null, null, null, null, false))));
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkSchema(List.of(
                new AttributeDef("kind", "x", "x", "ENUM", false, List.of(), null, null, null, false))));
        assertThrows(IllegalArgumentException.class, () -> PartCategory.checkSchema(List.of(
                new AttributeDef("a", "x", "x", "TEXT", false, null, null, null, null, false),
                new AttributeDef("a", "y", "y", "TEXT", false, null, null, null, null, false))));
        assertFalse(PartCategory.checkSchema(List.of(new AttributeDef("note", "Nota", "Note", "TEXT", false, null,
                null, null, null, true))).get(0).filterable(), "free text is not a filter");
    }

    @Test
    void recognisesTheDefectsOfTheCard() {
        PartCategory tires = category("llantas", null, List.of(), List.of("NEW"), null, "8.,llanta");
        PartCategory brakes = category("frenos", null, List.of(), List.of("NEW"), null, "fren");
        assertTrue(tires.matchesDefect("8.3", null, "Desgaste"));
        assertTrue(tires.matchesDefect(null, "Llantas", "x"));
        assertFalse(tires.matchesDefect("18.1", "Otros", "x"));
        assertTrue(brakes.matchesDefect("6.1", "Frenos", "Eficacia de frenado"));
        assertFalse(brakes.matchesDefect("8.3", "Llantas", "Desgaste"));
    }

    @Test
    void aChildUsesTheRulesOfItsParent() {
        PartCategory brakes = category("frenos", null, BATTERY, List.of("NEW", "REFURBISHED"), new BigDecimal("8"),
                "fren");
        PartCategory pads = category("frenos-pastillas", "frenos", List.of(), List.of("NEW"), null, null);
        CategoryDirectory directory = new CategoryDirectory(List.of(brakes, pads));
        CategoryDirectory.Rules rules = directory.rules("frenos-pastillas").orElseThrow();
        assertEquals(BATTERY.size(), rules.schema().size());
        assertEquals(new BigDecimal("8.00"), rules.commissionPct());
        assertEquals(Set.of(ProductCondition.NEW), rules.conditions());
        assertEquals(List.of("frenos", "frenos-pastillas"), directory.withChildren("frenos"));
        assertEquals("frenos", directory.root("frenos-pastillas"));
    }

    @Test
    void theCommissionOfAStoreGoesFromCategoryToStore() {
        PartsStore store = PartsStore.apply(java.util.UUID.randomUUID(), new PartsStore.Profile("Tienda", "Tienda SA",
                "3101123456", StoreKind.MIXED, "SAN_JOSE", "Escazú", "Calle 1", "2222-2222", "a@b.cr", null));
        BigDecimal global = new BigDecimal("10");
        assertEquals(new BigDecimal("6"), store.commissionFor("llantas", new BigDecimal("6"), global));
        assertEquals(global, store.commissionFor("otra", null, global));
        store.changeCommission(new BigDecimal("7"));
        assertEquals(new BigDecimal("7"), store.commissionFor("llantas", new BigDecimal("6"), global));
        store.changeCategoryCommission("llantas", new BigDecimal("4.5"));
        assertEquals(new BigDecimal("4.50"), store.commissionFor("llantas", new BigDecimal("6"), global));
        assertThrows(IllegalArgumentException.class, () -> store.changeCategoryCommission("llantas",
                new BigDecimal("60")));
        assertThrows(IllegalArgumentException.class, () -> PartsStore.apply(java.util.UUID.randomUUID(),
                new PartsStore.Profile("T", "T", "3101123456", StoreKind.MIXED, "SAN_JOSE", "x", "x", "x", "x",
                        "123")), "IBAN");
    }
}
