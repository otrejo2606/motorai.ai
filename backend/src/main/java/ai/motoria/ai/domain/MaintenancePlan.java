package ai.motoria.ai.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * One line of a reference maintenance plan loaded by an ADMIN with its declared source (add-costo-de-uso, V123): a
 * service, how often (kilometers, months or both) and a range of cost. It applies to a brand and model (optionally a
 * range of years) or to a segment by vehicle size. Like {@link RunningCost}, a row is never edited, only deactivated.
 */
@Entity
@Table(name = "maintenance_plan", schema = "ai")
public class MaintenancePlan extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "brand", length = 80)
    private String brand;

    @Column(name = "model", length = 80)
    private String model;

    @Column(name = "vehicle_size", length = 10)
    private String vehicleSize;

    @Column(name = "year_from")
    private Integer yearFrom;

    @Column(name = "year_to")
    private Integer yearTo;

    @Column(name = "service_kind", nullable = false, length = 30)
    private String serviceKind;

    @Column(name = "interval_km")
    private Integer intervalKm;

    @Column(name = "interval_months")
    private Integer intervalMonths;

    @Column(name = "cost_min", nullable = false, precision = 18, scale = 2)
    private BigDecimal costMin;

    @Column(name = "cost_max", nullable = false, precision = 18, scale = 2)
    private BigDecimal costMax;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "source_name", nullable = false, length = 200)
    private String sourceName;

    @Column(name = "source_date", nullable = false)
    private LocalDate sourceDate;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivated_by", length = 255)
    private String deactivatedBy;

    protected MaintenancePlan() {
    }

    /** What the ADMIN loads; already validated by {@code MaintenancePlanService}. */
    public record Data(String countryCode, String brand, String model, String vehicleSize, Integer yearFrom,
                       Integer yearTo, String serviceKind, Integer intervalKm, Integer intervalMonths,
                       BigDecimal costMin, BigDecimal costMax, String currency, String sourceName,
                       LocalDate sourceDate, String notes) {
    }

    public static MaintenancePlan load(Data data) {
        MaintenancePlan plan = new MaintenancePlan();
        plan.id = UUID.randomUUID();
        plan.countryCode = Objects.requireNonNull(data.countryCode());
        plan.brand = data.brand();
        plan.model = data.model();
        plan.vehicleSize = data.vehicleSize();
        plan.yearFrom = data.yearFrom();
        plan.yearTo = data.yearTo();
        plan.serviceKind = Objects.requireNonNull(data.serviceKind());
        plan.intervalKm = data.intervalKm();
        plan.intervalMonths = data.intervalMonths();
        plan.costMin = Objects.requireNonNull(data.costMin());
        plan.costMax = Objects.requireNonNull(data.costMax());
        plan.currency = Objects.requireNonNull(data.currency());
        plan.sourceName = Objects.requireNonNull(data.sourceName());
        plan.sourceDate = Objects.requireNonNull(data.sourceDate());
        plan.notes = data.notes();
        plan.active = true;
        return plan;
    }

    /** Retires the line (it stays as history). Idempotent. */
    public void deactivate(String by, Instant at) {
        if (!active) {
            return;
        }
        this.active = false;
        this.deactivatedBy = by;
        this.deactivatedAt = at;
    }

    /** A line of a model covers every year unless it declares a range. */
    public boolean covers(Integer modelYear) {
        if (!active) {
            return false;
        }
        if (yearFrom == null || yearTo == null) {
            return true;
        }
        return modelYear != null && yearFrom <= modelYear && modelYear <= yearTo;
    }

    public boolean ofModel() {
        return brand != null;
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getBrand() {
        return brand;
    }

    public String getModel() {
        return model;
    }

    public String getVehicleSize() {
        return vehicleSize;
    }

    public Integer getYearFrom() {
        return yearFrom;
    }

    public Integer getYearTo() {
        return yearTo;
    }

    public String getServiceKind() {
        return serviceKind;
    }

    public Integer getIntervalKm() {
        return intervalKm;
    }

    public Integer getIntervalMonths() {
        return intervalMonths;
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

    public String getSourceName() {
        return sourceName;
    }

    public LocalDate getSourceDate() {
        return sourceDate;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getDeactivatedAt() {
        return deactivatedAt;
    }

    public String getDeactivatedBy() {
        return deactivatedBy;
    }
}
