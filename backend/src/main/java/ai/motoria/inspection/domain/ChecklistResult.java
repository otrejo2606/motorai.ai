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

@Entity
@Table(name = "checklist_result", schema = "inspection")
public class ChecklistResult extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "item_code", nullable = false, length = 40)
    private String itemCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 20)
    private ChecklistOutcome result;

    @Column(name = "notes", length = 500)
    private String notes;

    protected ChecklistResult() {
    }

    public static ChecklistResult record(UUID inspectionId, String itemCode, ChecklistOutcome result, String notes) {
        ChecklistResult checklistResult = new ChecklistResult();
        checklistResult.id = UUID.randomUUID();
        checklistResult.inspectionId = Objects.requireNonNull(inspectionId);
        checklistResult.itemCode = Objects.requireNonNull(itemCode);
        checklistResult.result = Objects.requireNonNull(result);
        checklistResult.notes = notes;
        return checklistResult;
    }

    public void update(ChecklistOutcome result, String notes) {
        this.result = Objects.requireNonNull(result);
        this.notes = notes;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public String getItemCode() {
        return itemCode;
    }

    public ChecklistOutcome getResult() {
        return result;
    }

    public String getNotes() {
        return notes;
    }
}
