package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.Objects;

/**
 * Version (style) of a model by range of years (V41 catalog.version), code {@code <model>.<year from>.<version>}.
 * Loaded by an ADMIN from the form or a CSV file; renamed without changing the code, deactivated, never deleted.
 */
@Entity
@Table(name = "version", schema = "catalog")
public class CatalogVersion extends AuditableEntity {

    @Id
    @Column(name = "code", nullable = false, length = 160)
    private String code;

    @Column(name = "model_code", nullable = false, length = 120)
    private String modelCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "year_from", nullable = false)
    private int yearFrom;

    @Column(name = "year_to")
    private Integer yearTo;

    @Column(name = "body_type", length = 30)
    private String bodyType;

    @Column(name = "fuel_type", length = 12)
    private String fuelType;

    @Column(name = "displacement_cc")
    private Integer displacementCc;

    @Column(name = "drive_type", length = 6)
    private String driveType;

    @Column(name = "transmission", length = 12)
    private String transmission;

    @Column(name = "doors", columnDefinition = "smallint")
    private Integer doors;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private CatalogEnums.Source source;

    @Column(name = "source_ref", length = 40)
    private String sourceRef;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected CatalogVersion() {
    }

    /** The caller already validated the values (CatalogAdminService); here only nulls are refused. */
    public static CatalogVersion create(String code, String modelCode, String name, int yearFrom, Integer yearTo,
                                        String bodyType, String fuelType, Integer displacementCc, String driveType,
                                        String transmission, Integer doors) {
        CatalogVersion version = new CatalogVersion();
        version.code = Objects.requireNonNull(code);
        version.modelCode = Objects.requireNonNull(modelCode);
        version.name = Objects.requireNonNull(name);
        version.yearFrom = yearFrom;
        version.yearTo = yearTo;
        version.bodyType = bodyType;
        version.fuelType = fuelType;
        version.displacementCc = displacementCc;
        version.driveType = driveType;
        version.transmission = transmission;
        version.doors = doors;
        version.source = CatalogEnums.Source.MOTORIA;
        version.active = true;
        return version;
    }

    /** True when the version was sold in {@code year}; a null year matches every version. */
    public boolean coversYear(Integer year) {
        return year == null || (year >= yearFrom && (yearTo == null || year <= yearTo));
    }

    public void rename(String name) {
        this.name = Objects.requireNonNull(name);
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCode() {
        return code;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getName() {
        return name;
    }

    public int getYearFrom() {
        return yearFrom;
    }

    public Integer getYearTo() {
        return yearTo;
    }

    public String getBodyType() {
        return bodyType;
    }

    public String getFuelType() {
        return fuelType;
    }

    public Integer getDisplacementCc() {
        return displacementCc;
    }

    public String getDriveType() {
        return driveType;
    }

    public String getTransmission() {
        return transmission;
    }

    public Integer getDoors() {
        return doors;
    }

    public CatalogEnums.Source getSource() {
        return source;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    public boolean isActive() {
        return active;
    }
}
