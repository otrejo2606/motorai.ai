package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * WMI (ISO 3780) of the catalog (V41 catalog.wmi), loaded from NHTSA vPIC in V42. Read only in Motoria: it suggests and
 * checks the make of a VIN, it never blocks a listing.
 */
@Entity
@Table(name = "wmi", schema = "catalog")
public class CatalogWmi extends AuditableEntity {

    @Id
    @Column(name = "wmi", nullable = false, length = 6)
    private String wmi;

    @Column(name = "manufacturer_code", nullable = false, length = 40)
    private String manufacturerCode;

    @Column(name = "manufacturer_name", nullable = false, length = 200)
    private String manufacturerName;

    @Column(name = "country_name", length = 80)
    private String countryName;

    /** ISO 3166-1 alpha-2 country of the WMI by its first two characters (ISO 3780, SAE allocation; V70). */
    @Column(name = "country_code", length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 12)
    private CatalogEnums.VehicleType vehicleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private CatalogEnums.Source source;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected CatalogWmi() {
    }

    public String getWmi() {
        return wmi;
    }

    public String getManufacturerCode() {
        return manufacturerCode;
    }

    public String getManufacturerName() {
        return manufacturerName;
    }

    public String getCountryName() {
        return countryName;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public CatalogEnums.VehicleType getVehicleType() {
        return vehicleType;
    }

    public CatalogEnums.Source getSource() {
        return source;
    }

    public boolean isActive() {
        return active;
    }
}
