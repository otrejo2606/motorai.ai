package ai.motoria.parts.domain;

import java.util.List;

/**
 * Definition of an attribute of a category (add-marketplace-accesorios), stored as JSON in the category so a new
 * category needs no new table. {@code filterable} ENUM and BOOLEAN attributes become filters with counts.
 *
 * @param key     stable key, e.g. boltPattern
 * @param type    TEXT, NUMBER, INTEGER, ENUM or BOOLEAN
 * @param options allowed values of an ENUM
 * @param unit    shown after the value, e.g. Ah
 */
public record AttributeDef(String key, String labelEs, String labelEn, String type, boolean required,
                           List<String> options, Double min, Double max, String unit, boolean filterable) {

    public static final List<String> TYPES = List.of("TEXT", "NUMBER", "INTEGER", "ENUM", "BOOLEAN");

    public AttributeDef {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
