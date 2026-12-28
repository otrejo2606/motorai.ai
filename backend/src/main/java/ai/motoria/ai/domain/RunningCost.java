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
 * Consumption and yearly maintenance cost of a brand and model for a range of years, loaded by an ADMIN with its
 * declared source (add-comparador-precio, design D8). The comparator shows them only when a row exists; otherwise it
 * says "sin dato". Like {@link ReferencePrice}, a loaded row is never edited, only deactivated.
 */
@Entity
@Table(name = "running_cost", schema = "ai")
public class RunningCost extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "brand", nullable = false, length = 80)
    private String brand;

    @Column(name = "model", nullable = false, length = 80)
    private String model;

    @Column(name = "year_from", nullable = false)
    private int yearFrom;

    @Column(name = "year_to", nullable = false)
    private int yearTo;

    @Column(name = "km_per_liter", precision = 6, scale = 2)
    private BigDecimal kmPerLiter;

    @Column(name = "maintenance_per_year", precision = 18, scale = 2)
    private BigDecimal maintenancePerYear;

    @Column(name = "currency", length = 3)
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

    protected RunningCost() {
    }

    /**
     * The caller already validated the values ({@code RunningCostService}): at least one of consumption or maintenance,
     * and the currency with the maintenance cost.
     */
    public static RunningCost load(String countryCode, String brand, String model, int yearFrom, int yearTo,
                                   BigDecimal kmPerLiter, BigDecimal maintenancePerYear, String currency,
                                   String sourceName, LocalDate sourceDate, String notes) {
        RunningCost cost = new RunningCost();
        cost.id = UUID.randomUUID();
        cost.countryCode = Objects.requireNonNull(countryCode);
        cost.brand = Objects.requireNonNull(brand);
        cost.model = Objects.requireNonNull(model);
        cost.yearFrom = yearFrom;
        cost.yearTo = yearTo;
        cost.kmPerLiter = kmPerLiter;
        cost.maintenancePerYear = maintenancePerYear;
        cost.currency = currency;
        cost.sourceName = Objects.requireNonNull(sourceName);
        cost.sourceDate = Objects.requireNonNull(sourceDate);
        cost.notes = notes;
        cost.active = true;
        return cost;
    }

    /**
     * Retires the value (it stays as history). Idempotent.
     */
    public void deactivate(String by, Instant at) {
        if (!active) {
            return;
        }
        this.active = false;
        this.deactivatedBy = by;
        this.deactivatedAt = at;
    }

    public boolean covers(int modelYear) {
        return active && yearFrom <= modelYear && modelYear <= yearTo;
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

    public int getYearFrom() {
        return yearFrom;
    }

    public int getYearTo() {
        return yearTo;
    }

    public BigDecimal getKmPerLiter() {
        return kmPerLiter;
    }

    public BigDecimal getMaintenancePerYear() {
        return maintenancePerYear;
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
