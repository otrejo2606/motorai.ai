package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Active diagnostic trouble code read by the partner's OBD scanner, with its description.
 */
@Entity
@Table(name = "obd_code", schema = "inspection")
public class ObdCode extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "code", nullable = false, length = 10)
    private String code;

    @Column(name = "description", length = 300)
    private String description;

    protected ObdCode() {
    }

    public static ObdCode record(UUID inspectionId, String code, String description) {
        ObdCode obdCode = new ObdCode();
        obdCode.id = UUID.randomUUID();
        obdCode.inspectionId = Objects.requireNonNull(inspectionId);
        obdCode.code = Objects.requireNonNull(code);
        obdCode.description = description;
        return obdCode;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }
}
