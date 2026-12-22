package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Category of the marketplace (add-marketplace-accesorios), managed from the backoffice instead of a closed enum:
 * names es/en, icon, order, active, optional parent, allowed conditions, default commission, whether products can be
 * installed, whether it uses the tire size, the words that recognize a TIVE defect of the category and the schema of
 * its own attributes. A child without its own schema, conditions or commission uses its parent's.
 */
@Entity
@Table(name = "category", schema = "parts")
public class PartCategory extends AuditableEntity {

    public static final Pattern CODE = Pattern.compile("^[a-z0-9][a-z0-9-]{1,39}$");
    private static final Pattern KEY = Pattern.compile("^[a-zA-Z][a-zA-Z0-9]{0,29}$");
    public static final int MAX_ATTRIBUTES = 20;

    @Id
    private UUID id;

    @Column(name = "code", nullable = false, length = 40, updatable = false)
    private String code;

    @Column(name = "parent_code", length = 40)
    private String parentCode;

    @Column(name = "name_es", nullable = false, length = 80)
    private String nameEs;

    @Column(name = "name_en", nullable = false, length = 80)
    private String nameEn;

    @Column(name = "icon", nullable = false, length = 30)
    private String icon;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "installable", nullable = false)
    private boolean installable;

    @Column(name = "tire_sizing", nullable = false)
    private boolean tireSizing;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conditions", nullable = false, columnDefinition = "jsonb")
    private List<String> conditions = new ArrayList<>();

    @Column(name = "commission_pct", precision = 5, scale = 2)
    private BigDecimal commissionPct;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "attribute_schema", nullable = false, columnDefinition = "jsonb")
    private List<AttributeDef> attributeSchema = new ArrayList<>();

    @Column(name = "tive_match", length = 200)
    private String tiveMatch;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartCategory() {
    }

    /** What the backoffice writes about a category. */
    public record Data(String parentCode, String nameEs, String nameEn, String icon, int sortOrder, boolean active,
                       boolean installable, boolean tireSizing, List<String> conditions, BigDecimal commissionPct,
                       List<AttributeDef> attributes, String tiveMatch) {
    }

    public static PartCategory create(String code, Data data) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("code");
        }
        PartCategory category = new PartCategory();
        category.id = UUID.randomUUID();
        category.code = code;
        category.update(data);
        return category;
    }

    public void update(Data data) {
        String es = PartOffer.text(data.nameEs(), 80);
        String en = PartOffer.text(data.nameEn(), 80);
        String cleanIcon = PartOffer.text(data.icon(), 30);
        if (es == null) {
            throw new IllegalArgumentException("nameEs");
        }
        if (en == null) {
            throw new IllegalArgumentException("nameEn");
        }
        if (cleanIcon == null || !cleanIcon.matches("[a-z0-9-]{1,30}")) {
            throw new IllegalArgumentException("icon");
        }
        String parent = PartOffer.text(data.parentCode(), 40);
        if (parent != null && (parent.equals(code) || !CODE.matcher(parent).matches())) {
            throw new IllegalArgumentException("parentCode");
        }
        if (data.commissionPct() != null && (data.commissionPct().signum() < 0
                || data.commissionPct().compareTo(PartsStore.MAX_COMMISSION) > 0)) {
            throw new IllegalArgumentException("commissionPct");
        }
        List<String> cleanConditions = new ArrayList<>();
        for (String condition : data.conditions() == null ? List.<String>of() : data.conditions()) {
            try {
                String name = ProductCondition.valueOf(condition).name();
                if (!cleanConditions.contains(name)) {
                    cleanConditions.add(name);
                }
            } catch (IllegalArgumentException | NullPointerException exception) {
                throw new IllegalArgumentException("conditions");
            }
        }
        this.parentCode = parent;
        this.nameEs = es;
        this.nameEn = en;
        this.icon = cleanIcon;
        this.sortOrder = data.sortOrder();
        this.active = data.active();
        this.installable = data.installable();
        this.tireSizing = data.tireSizing();
        this.conditions = cleanConditions;
        this.commissionPct = data.commissionPct() == null ? null : data.commissionPct().setScale(2, RoundingMode.HALF_UP);
        this.attributeSchema = checkSchema(data.attributes());
        this.tiveMatch = PartOffer.text(data.tiveMatch(), 200);
    }

    /** Checks an attribute schema written in the backoffice. */
    public static List<AttributeDef> checkSchema(List<AttributeDef> attributes) {
        List<AttributeDef> clean = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        if (attributes == null) {
            return clean;
        }
        if (attributes.size() > MAX_ATTRIBUTES) {
            throw new IllegalArgumentException("attributes");
        }
        for (AttributeDef def : attributes) {
            if (def == null || def.key() == null || !KEY.matcher(def.key()).matches() || !keys.add(def.key())
                    || !AttributeDef.TYPES.contains(def.type()) || PartOffer.text(def.labelEs(), 60) == null
                    || PartOffer.text(def.labelEn(), 60) == null) {
                throw new IllegalArgumentException("attributes");
            }
            if (def.type().equals("ENUM") && (def.options().isEmpty() || def.options().size() > 60
                    || def.options().stream().anyMatch(option -> PartOffer.text(option, 40) == null))) {
                throw new IllegalArgumentException("attributes");
            }
            if (def.min() != null && def.max() != null && def.min() > def.max()) {
                throw new IllegalArgumentException("attributes");
            }
            clean.add(new AttributeDef(def.key(), def.labelEs().strip(), def.labelEn().strip(), def.type(),
                    def.required(), def.type().equals("ENUM") ? def.options().stream().map(String::strip).toList()
                    : List.of(), def.min(), def.max(), PartOffer.text(def.unit(), 10),
                    def.filterable() && (def.type().equals("ENUM") || def.type().equals("BOOLEAN")
                            || def.type().equals("INTEGER"))));
        }
        return clean;
    }

    /**
     * Checks and normalizes the attribute values of a product against an effective schema. Unknown keys are rejected;
     * the error names the attribute ({@code attr:boltPattern}).
     */
    public static Map<String, String> checkValues(List<AttributeDef> schema, Map<String, String> values) {
        Map<String, String> input = values == null ? Map.of() : values;
        Map<String, AttributeDef> byKey = new LinkedHashMap<>();
        schema.forEach(def -> byKey.put(def.key(), def));
        for (String key : input.keySet()) {
            if (!byKey.containsKey(key)) {
                throw new IllegalArgumentException("attr:" + key);
            }
        }
        Map<String, String> clean = new LinkedHashMap<>();
        for (AttributeDef def : schema) {
            String raw = PartOffer.text(input.get(def.key()), 80);
            if (raw == null) {
                if (def.required()) {
                    throw new IllegalArgumentException("attr:" + def.key());
                }
                continue;
            }
            clean.put(def.key(), value(def, raw));
        }
        return clean;
    }

    private static String value(AttributeDef def, String raw) {
        String error = "attr:" + def.key();
        switch (def.type()) {
            case "ENUM" -> {
                return def.options().stream().filter(option -> option.equalsIgnoreCase(raw)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException(error));
            }
            case "BOOLEAN" -> {
                String lower = raw.toLowerCase(Locale.ROOT);
                if (Set.of("true", "si", "sí", "1", "yes").contains(lower)) {
                    return "true";
                }
                if (Set.of("false", "no", "0").contains(lower)) {
                    return "false";
                }
                throw new IllegalArgumentException(error);
            }
            case "INTEGER", "NUMBER" -> {
                BigDecimal number;
                try {
                    number = new BigDecimal(raw.replace(',', '.'));
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException(error);
                }
                if (def.type().equals("INTEGER") && number.stripTrailingZeros().scale() > 0
                        || def.min() != null && number.doubleValue() < def.min()
                        || def.max() != null && number.doubleValue() > def.max()) {
                    throw new IllegalArgumentException(error);
                }
                return number.stripTrailingZeros().toPlainString();
            }
            default -> {
                return raw;
            }
        }
    }

    /** Whether a TIVE defect (code and group as printed) belongs to this category. */
    public boolean matchesDefect(String defectCode, String group, String description) {
        if (tiveMatch == null) {
            return false;
        }
        String code = defectCode == null ? "" : defectCode.strip();
        String text = ((group == null ? "" : group) + " " + (description == null ? "" : description))
                .toLowerCase(Locale.ROOT);
        for (String word : tiveMatch.split(",")) {
            String clean = word.strip().toLowerCase(Locale.ROOT);
            if (clean.isEmpty()) {
                continue;
            }
            if (Character.isDigit(clean.charAt(0))) {
                String prefix = clean.endsWith(".") ? clean : clean + ".";
                if (code.equals(clean.replaceAll("\\.$", "")) || code.startsWith(prefix)) {
                    return true;
                }
            } else if (group != null && group.toLowerCase(Locale.ROOT).contains(clean)) {
                return true;
            } else if (group == null && text.contains(clean)) {
                return true;
            }
        }
        return false;
    }

    public boolean allows(ProductCondition condition) {
        return conditions.contains(condition.name());
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getParentCode() {
        return parentCode;
    }

    public String getNameEs() {
        return nameEs;
    }

    public String getNameEn() {
        return nameEn;
    }

    public String getIcon() {
        return icon;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isInstallable() {
        return installable;
    }

    public boolean isTireSizing() {
        return tireSizing;
    }

    public List<String> getConditions() {
        return List.copyOf(conditions);
    }

    public BigDecimal getCommissionPct() {
        return commissionPct;
    }

    public List<AttributeDef> getAttributeSchema() {
        return List.copyOf(attributeSchema);
    }

    public String getTiveMatch() {
        return tiveMatch;
    }
}
