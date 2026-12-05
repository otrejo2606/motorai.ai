package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Configurable point of the mechanical checklist per country (red-aliados "Revision fisica complementaria"), seeded
 * by V23 and edited by ADMIN.
 */
@Entity
@Table(name = "checklist_item", schema = "inspection")
public class ChecklistItem extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ChecklistCategory category;

    @Column(name = "required", nullable = false)
    private boolean required;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "label_key", nullable = false, length = 120)
    private String labelKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "fail_effect", nullable = false, length = 20)
    private FailEffect failEffect;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected ChecklistItem() {
    }

    public static ChecklistItem create(String countryCode, String code) {
        ChecklistItem item = new ChecklistItem();
        item.id = UUID.randomUUID();
        item.countryCode = Objects.requireNonNull(countryCode);
        item.code = Objects.requireNonNull(code);
        return item;
    }

    public void update(ChecklistCategory category, boolean required, int displayOrder, String labelKey,
                       FailEffect failEffect, boolean active) {
        this.category = Objects.requireNonNull(category);
        this.required = required;
        this.displayOrder = displayOrder;
        this.labelKey = Objects.requireNonNull(labelKey);
        this.failEffect = Objects.requireNonNull(failEffect);
        this.active = active;
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getCode() {
        return code;
    }

    public ChecklistCategory getCategory() {
        return category;
    }

    public boolean isRequired() {
        return required;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public String getLabelKey() {
        return labelKey;
    }

    public FailEffect getFailEffect() {
        return failEffect;
    }

    public boolean isActive() {
        return active;
    }
}
