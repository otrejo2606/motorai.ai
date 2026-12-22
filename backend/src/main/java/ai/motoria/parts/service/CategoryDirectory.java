package ai.motoria.parts.service;

import ai.motoria.parts.domain.AttributeDef;
import ai.motoria.parts.domain.PartCategory;
import ai.motoria.parts.domain.ProductCondition;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The categories of the marketplace with the rules a child takes from its parent (add-marketplace-accesorios): a child
 * without its own attribute schema, commission or conditions uses its parent's. Built from one read of the table.
 */
public final class CategoryDirectory {

    /** A category with its effective rules. */
    public record Rules(PartCategory category, List<AttributeDef> schema, Set<ProductCondition> conditions,
                        BigDecimal commissionPct, boolean installable, boolean tireSizing) {

        public String code() {
            return category.getCode();
        }

        public String name(boolean english) {
            return english ? category.getNameEn() : category.getNameEs();
        }
    }

    private final Map<String, PartCategory> byCode = new LinkedHashMap<>();
    private final Map<String, Rules> rules = new LinkedHashMap<>();

    public CategoryDirectory(Collection<PartCategory> categories) {
        categories.forEach(category -> byCode.put(category.getCode(), category));
        categories.forEach(category -> rules.put(category.getCode(), resolve(category)));
    }

    private Rules resolve(PartCategory category) {
        PartCategory parent = category.getParentCode() == null ? null : byCode.get(category.getParentCode());
        List<AttributeDef> schema = !category.getAttributeSchema().isEmpty() || parent == null
                ? category.getAttributeSchema() : parent.getAttributeSchema();
        List<String> conditions = !category.getConditions().isEmpty() || parent == null ? category.getConditions()
                : parent.getConditions();
        Set<ProductCondition> allowed = new LinkedHashSet<>();
        conditions.forEach(condition -> allowed.add(ProductCondition.valueOf(condition)));
        BigDecimal commission = category.getCommissionPct() != null || parent == null ? category.getCommissionPct()
                : parent.getCommissionPct();
        return new Rules(category, schema, allowed, commission, category.isInstallable(),
                category.isTireSizing() || parent != null && parent.isTireSizing());
    }

    public Optional<Rules> rules(String code) {
        return Optional.ofNullable(code == null ? null : rules.get(code));
    }

    public Optional<PartCategory> category(String code) {
        return Optional.ofNullable(code == null ? null : byCode.get(code));
    }

    public List<PartCategory> all() {
        return List.copyOf(byCode.values());
    }

    /** A category and its descendants (a search in «Frenos» includes «Pastillas de freno»). */
    public List<String> withChildren(String code) {
        List<String> codes = new ArrayList<>();
        if (!byCode.containsKey(code)) {
            return codes;
        }
        codes.add(code);
        for (int index = 0; index < codes.size(); index++) {
            String current = codes.get(index);
            byCode.values().stream().filter(category -> current.equals(category.getParentCode()))
                    .map(PartCategory::getCode).filter(child -> !codes.contains(child)).forEach(codes::add);
        }
        return codes;
    }

    /** The top-level category of a code (itself when it has no parent). */
    public String root(String code) {
        String current = code;
        for (int depth = 0; depth < 5; depth++) {
            PartCategory category = byCode.get(current);
            if (category == null || category.getParentCode() == null) {
                return current;
            }
            current = category.getParentCode();
        }
        return current;
    }

    public String name(String code, boolean english) {
        PartCategory category = byCode.get(code);
        return category == null ? code : english ? category.getNameEn() : category.getNameEs();
    }
}
