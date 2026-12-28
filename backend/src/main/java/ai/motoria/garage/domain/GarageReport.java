package ai.motoria.garage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A dated report kept with a car of the garage: a delivered verification order or a completed inspection (with the
 * certification level, if any). Only a reference: the report itself stays in its module and keeps its access rules.
 * When the owner removes it, the row stays without data of the report so it is not linked again.
 */
@Entity
@Table(name = "report", schema = "garage")
public class GarageReport extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "car_id", nullable = false, updatable = false)
    private UUID carId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 15, updatable = false)
    private GarageReportKind kind;

    @Column(name = "source_id", nullable = false, updatable = false)
    private UUID sourceId;

    @Column(name = "code", length = 20)
    private String code;

    @Column(name = "level", length = 30)
    private String level;

    @Column(name = "report_date", nullable = false)
    private Instant reportDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "saved_by", nullable = false, length = 4)
    private GarageReportSource savedBy;

    @Column(name = "removed_at")
    private Instant removedAt;

    protected GarageReport() {
    }

    public static GarageReport link(UUID carId, GarageReportKind kind, UUID sourceId, String code, String level,
                                    Instant reportDate, GarageReportSource savedBy) {
        GarageReport report = new GarageReport();
        report.id = UUID.randomUUID();
        report.carId = Objects.requireNonNull(carId);
        report.kind = Objects.requireNonNull(kind);
        report.sourceId = Objects.requireNonNull(sourceId);
        report.code = code;
        report.level = level;
        report.reportDate = Objects.requireNonNull(reportDate);
        report.savedBy = Objects.requireNonNull(savedBy);
        return report;
    }

    /** Hidden from the garage and never linked again automatically. */
    public void remove(Instant now) {
        removedAt = Objects.requireNonNull(now);
    }

    /** Saved again with one click by the owner. */
    public void restore() {
        removedAt = null;
        savedBy = GarageReportSource.USER;
    }

    public boolean isRemoved() {
        return removedAt != null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCarId() {
        return carId;
    }

    public GarageReportKind getKind() {
        return kind;
    }

    public UUID getSourceId() {
        return sourceId;
    }

    public String getCode() {
        return code;
    }

    public String getLevel() {
        return level;
    }

    public Instant getReportDate() {
        return reportDate;
    }

    public GarageReportSource getSavedBy() {
        return savedBy;
    }

    public Instant getRemovedAt() {
        return removedAt;
    }
}
