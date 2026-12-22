package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.common.port.ObdProtocol;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;
import java.util.UUID;

/**
 * Scanner report the workshop imported into an inspection (add-lectura-obd, design D4). The original file (or the
 * pasted text) is kept as evidence in the private bucket; the key is built from ids, never from the file name.
 */
@Entity
@Table(name = "obd_report", schema = "inspection")
public class ObdReport extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "storage_key", nullable = false, length = 200)
    private String storageKey;

    @Column(name = "file_name", length = 200)
    private String fileName;

    @Column(name = "content_type", nullable = false, length = 60)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 8)
    private ObdProtocol protocol;

    @Column(name = "detected_vin", length = 17)
    private String detectedVin;

    @Column(name = "detected_km")
    private Integer detectedKm;

    @Column(name = "ai_used", nullable = false)
    private boolean aiUsed;

    @Column(name = "ai_inference_id")
    private UUID aiInferenceId;

    @Column(name = "code_count", nullable = false)
    private int codeCount;

    @Column(name = "no_codes", nullable = false)
    private boolean noCodes;

    @Column(name = "uploaded_by", nullable = false)
    private UUID uploadedBy;

    protected ObdReport() {
    }

    public static ObdReport record(UUID id, UUID inspectionId, String storageKey, String fileName, String contentType,
                                   int sizeBytes, String sha256, ObdProtocol protocol, String detectedVin,
                                   Integer detectedKm, boolean aiUsed, UUID aiInferenceId, int codeCount,
                                   UUID uploadedBy) {
        ObdReport report = new ObdReport();
        report.id = Objects.requireNonNull(id);
        report.inspectionId = Objects.requireNonNull(inspectionId);
        report.storageKey = Objects.requireNonNull(storageKey);
        report.fileName = fileName;
        report.contentType = Objects.requireNonNull(contentType);
        report.sizeBytes = sizeBytes;
        report.sha256 = Objects.requireNonNull(sha256);
        report.protocol = Objects.requireNonNull(protocol);
        report.detectedVin = detectedVin;
        report.detectedKm = detectedKm;
        report.aiUsed = aiUsed;
        report.aiInferenceId = aiInferenceId;
        report.codeCount = codeCount;
        report.noCodes = codeCount == 0;
        report.uploadedBy = Objects.requireNonNull(uploadedBy);
        return report;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getFileName() {
        return fileName;
    }

    public String getContentType() {
        return contentType;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public ObdProtocol getProtocol() {
        return protocol;
    }

    public String getDetectedVin() {
        return detectedVin;
    }

    public Integer getDetectedKm() {
        return detectedKm;
    }

    public boolean isAiUsed() {
        return aiUsed;
    }

    public UUID getAiInferenceId() {
        return aiInferenceId;
    }

    public int getCodeCount() {
        return codeCount;
    }

    public boolean isNoCodes() {
        return noCodes;
    }

    public UUID getUploadedBy() {
        return uploadedBy;
    }
}
