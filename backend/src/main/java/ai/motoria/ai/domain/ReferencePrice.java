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
 * Reference price loaded by an ADMIN for the cold start of the fair price (add-comparador-precio, design D3): brand,
 * model, year, optional version and mileage range, price, declared source, source date and validity. A loaded row is
 * never edited: a correction deactivates it and loads a new one, so the audit columns keep who loaded and who retired
 * each value.
 */
@Entity
@Table(name = "reference_price", schema = "ai")
public class ReferencePrice extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "brand", nullable = false, length = 80)
    private String brand;

    @Column(name = "model", nullable = false, length = 80)
    private String model;

    @Column(name = "model_year", nullable = false)
    private int modelYear;

    @Column(name = "version_label", length = 80)
    private String versionLabel;

    @Column(name = "mileage_min")
    private Integer mileageMin;

    @Column(name = "mileage_max")
    private Integer mileageMax;

    @Column(name = "price", nullable = false, precision = 18, scale = 2)
    private BigDecimal price;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "source_name", nullable = false, length = 200)
    private String sourceName;

    @Column(name = "source_date", nullable = false)
    private LocalDate sourceDate;

    @Column(name = "valid_from", nullable = false)
    private LocalDate validFrom;

    @Column(name = "valid_until", nullable = false)
    private LocalDate validUntil;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "deactivated_at")
    private Instant deactivatedAt;

    @Column(name = "deactivated_by", length = 255)
    private String deactivatedBy;

    /** Catalog model picked by the ADMIN (add-catalogo-vehiculos, V41); null for text-only references. */
    @Column(name = "catalog_model_code", length = 120)
    private String catalogModelCode;

    /** Catalog version picked by the ADMIN; null when none. */
    @Column(name = "catalog_version_code", length = 160)
    private String catalogVersionCode;

    protected ReferencePrice() {
    }

    /**
     * The caller already validated the values ({@code ReferencePriceService}); here only nulls are refused.
     */
    public static ReferencePrice load(String countryCode, String brand, String model, int modelYear, String versionLabel,
                                      Integer mileageMin, Integer mileageMax, BigDecimal price, String currency,
                                      String sourceName, LocalDate sourceDate, LocalDate validFrom, LocalDate validUntil,
                                      String notes) {
        ReferencePrice reference = new ReferencePrice();
        reference.id = UUID.randomUUID();
        reference.countryCode = Objects.requireNonNull(countryCode);
        reference.brand = Objects.requireNonNull(brand);
        reference.model = Objects.requireNonNull(model);
        reference.modelYear = modelYear;
        reference.versionLabel = versionLabel;
        reference.mileageMin = mileageMin;
        reference.mileageMax = mileageMax;
        reference.price = Objects.requireNonNull(price);
        reference.currency = Objects.requireNonNull(currency);
        reference.sourceName = Objects.requireNonNull(sourceName);
        reference.sourceDate = Objects.requireNonNull(sourceDate);
        reference.validFrom = Objects.requireNonNull(validFrom);
        reference.validUntil = Objects.requireNonNull(validUntil);
        reference.notes = notes;
        reference.active = true;
        return reference;
    }

    /**
     * Catalog codes of a reference being loaded (add-catalogo-vehiculos); checked by the caller through the catalog
     * port. Only before the row is persisted: a loaded row is never edited.
     */
    public ReferencePrice withCatalog(String modelCode, String versionCode) {
        if (versionCode != null && modelCode == null) {
            throw new IllegalArgumentException("A catalog version needs its model");
        }
        this.catalogModelCode = modelCode;
        this.catalogVersionCode = versionCode;
        return this;
    }

    public String getCatalogModelCode() {
        return catalogModelCode;
    }

    public String getCatalogVersionCode() {
        return catalogVersionCode;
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

    public boolean isInForce(LocalDate day) {
        return active && !validFrom.isAfter(day) && !validUntil.isBefore(day);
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

    public int getModelYear() {
        return modelYear;
    }

    public String getVersionLabel() {
        return versionLabel;
    }

    public Integer getMileageMin() {
        return mileageMin;
    }

    public Integer getMileageMax() {
        return mileageMax;
    }

    public BigDecimal getPrice() {
        return price;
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

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public LocalDate getValidUntil() {
        return validUntil;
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
