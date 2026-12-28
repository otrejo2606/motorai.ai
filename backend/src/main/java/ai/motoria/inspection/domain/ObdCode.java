package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.common.port.ObdProtocol;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Diagnostic trouble code read by the partner's OBD scanner (add-lectura-obd). {@code description} is the text the
 * workshop or the report gave; the catalog description, severity and system are resolved when the code is saved and
 * kept as they were then, so a later catalog change does not rewrite a past inspection.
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

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 8)
    private ObdProtocol protocol;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private ObdCodeStatus status;

    @Column(name = "fault_byte", length = 2)
    private String faultByte;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", length = 10)
    private DtcSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "system", length = 12)
    private DtcSystem system;

    @Column(name = "catalog_description", length = 300)
    private String catalogDescription;

    @Column(name = "catalog_source", length = 120)
    private String catalogSource;

    @Column(name = "severity_rule", length = 20)
    private String severityRule;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, length = 16)
    private ObdCodeOrigin origin;

    @Column(name = "report_id")
    private UUID reportId;

    protected ObdCode() {
    }

    public static ObdCode record(UUID inspectionId, String code, String description) {
        return record(inspectionId, ObdProtocol.OBD_II, code, description, ObdCodeStatus.ACTIVE, null,
                ObdCodeOrigin.MANUAL, null, null);
    }

    public static ObdCode record(UUID inspectionId, ObdProtocol protocol, String code, String description,
                                 ObdCodeStatus status, String faultByte, ObdCodeOrigin origin, UUID reportId,
                                 DtcResolution resolution) {
        ObdCode obdCode = new ObdCode();
        obdCode.id = UUID.randomUUID();
        obdCode.inspectionId = Objects.requireNonNull(inspectionId);
        obdCode.code = Objects.requireNonNull(code);
        obdCode.description = description;
        obdCode.protocol = protocol == null ? ObdProtocol.OBD_II : protocol;
        obdCode.status = status == null ? ObdCodeStatus.ACTIVE : status;
        obdCode.faultByte = faultByte;
        obdCode.origin = origin == null ? ObdCodeOrigin.MANUAL : origin;
        obdCode.reportId = reportId;
        if (resolution != null) {
            obdCode.severity = resolution.severity();
            obdCode.system = resolution.system();
            obdCode.catalogDescription = resolution.description();
            obdCode.catalogSource = resolution.source();
            obdCode.severityRule = resolution.rule();
        }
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

    public ObdProtocol getProtocol() {
        return protocol == null ? ObdProtocol.OBD_II : protocol;
    }

    public ObdCodeStatus getStatus() {
        return status == null ? ObdCodeStatus.ACTIVE : status;
    }

    public String getFaultByte() {
        return faultByte;
    }

    public DtcSeverity getSeverity() {
        return severity;
    }

    public DtcSystem getSystem() {
        return system;
    }

    public String getCatalogDescription() {
        return catalogDescription;
    }

    public String getCatalogSource() {
        return catalogSource;
    }

    public String getSeverityRule() {
        return severityRule;
    }

    public ObdCodeOrigin getOrigin() {
        return origin;
    }

    public UUID getReportId() {
        return reportId;
    }

    /** Catalog description, otherwise the one the workshop or the report gave. */
    public String displayDescription() {
        return catalogDescription != null ? catalogDescription : description;
    }
}
