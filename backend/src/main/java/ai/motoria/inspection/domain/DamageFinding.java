package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

/**
 * Damage by panel (base requirement "Peritaje por IA tipo inspeccion de seguro"): type, severity, slot and box on the
 * photo, confidence and repair cost range taken from the configured table of its severity.
 */
@Entity
@Table(name = "damage_finding", schema = "inspection")
public class DamageFinding extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "panel", nullable = false, length = 30)
    private VehiclePanel panel;

    @Enumerated(EnumType.STRING)
    @Column(name = "damage_type", nullable = false, length = 30)
    private DamageType damageType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 20)
    private DamageSeverity severity;

    @Column(name = "photo_slot", length = 30)
    private String photoSlot;

    @Column(name = "box_x", precision = 5, scale = 4)
    private BigDecimal boxX;

    @Column(name = "box_y", precision = 5, scale = 4)
    private BigDecimal boxY;

    @Column(name = "box_w", precision = 5, scale = 4)
    private BigDecimal boxWidth;

    @Column(name = "box_h", precision = 5, scale = 4)
    private BigDecimal boxHeight;

    @Column(name = "confidence", precision = 5, scale = 4)
    private BigDecimal confidence;

    @Column(name = "cost_min", precision = 14, scale = 2)
    private BigDecimal costMin;

    @Column(name = "cost_max", precision = 14, scale = 2)
    private BigDecimal costMax;

    @Column(name = "currency", length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private FindingSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private FindingStatus status;

    @Column(name = "notes", length = 500)
    private String notes;

    protected DamageFinding() {
    }

    public static DamageFinding fromAi(UUID inspectionId, VehiclePanel panel, DamageType type, DamageSeverity severity,
                                       String slot, double x, double y, double width, double height, double confidence,
                                       CostRange cost) {
        DamageFinding finding = base(inspectionId, panel, type, severity, slot, cost);
        finding.boxX = fraction(x);
        finding.boxY = fraction(y);
        finding.boxWidth = fraction(width);
        finding.boxHeight = fraction(height);
        finding.confidence = fraction(confidence);
        finding.source = FindingSource.AI;
        finding.status = FindingStatus.PROPOSED;
        return finding;
    }

    public static DamageFinding byAnalyst(UUID inspectionId, VehiclePanel panel, DamageType type, DamageSeverity severity,
                                          String slot, String notes, CostRange cost) {
        DamageFinding finding = base(inspectionId, panel, type, severity, slot, cost);
        finding.source = FindingSource.ANALYST;
        finding.status = FindingStatus.CONFIRMED;
        finding.notes = notes;
        return finding;
    }

    private static DamageFinding base(UUID inspectionId, VehiclePanel panel, DamageType type, DamageSeverity severity,
                                      String slot, CostRange cost) {
        DamageFinding finding = new DamageFinding();
        finding.id = UUID.randomUUID();
        finding.inspectionId = Objects.requireNonNull(inspectionId);
        finding.panel = Objects.requireNonNull(panel);
        finding.damageType = Objects.requireNonNull(type);
        finding.severity = Objects.requireNonNull(severity);
        finding.photoSlot = slot;
        if (cost != null) {
            finding.costMin = cost.min();
            finding.costMax = cost.max();
            finding.currency = cost.currency();
        }
        return finding;
    }

    public void review(FindingStatus decision) {
        if (decision == FindingStatus.PROPOSED) {
            throw new IllegalArgumentException("The analyst confirms or dismisses a finding");
        }
        this.status = decision;
    }

    public boolean counts() {
        return status != FindingStatus.DISMISSED;
    }

    private static BigDecimal fraction(double value) {
        return BigDecimal.valueOf(Math.max(0.0, Math.min(1.0, value))).setScale(4, RoundingMode.HALF_UP);
    }

    public UUID getId() {
        return id;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public VehiclePanel getPanel() {
        return panel;
    }

    public DamageType getDamageType() {
        return damageType;
    }

    public DamageSeverity getSeverity() {
        return severity;
    }

    public String getPhotoSlot() {
        return photoSlot;
    }

    public BigDecimal getBoxX() {
        return boxX;
    }

    public BigDecimal getBoxY() {
        return boxY;
    }

    public BigDecimal getBoxWidth() {
        return boxWidth;
    }

    public BigDecimal getBoxHeight() {
        return boxHeight;
    }

    public BigDecimal getConfidence() {
        return confidence;
    }

    public BigDecimal getCostMin() {
        return costMin;
    }

    public BigDecimal getCostMax() {
        return costMax;
    }

    public String getCurrency() {
        return currency;
    }

    public FindingSource getSource() {
        return source;
    }

    public FindingStatus getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }
}
