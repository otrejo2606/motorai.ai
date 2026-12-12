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
 * Commercial make of the canonical catalog (V41 catalog.make). The code never changes: a rename only changes the name,
 * and a make that should no longer be offered is deactivated, never deleted.
 */
@Entity
@Table(name = "make", schema = "catalog")
public class CatalogMake extends AuditableEntity {

    @Id
    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "manufacturer_code", length = 40)
    private String manufacturerCode;

    @Column(name = "vehicle_types", nullable = false, length = 80)
    private String vehicleTypes;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private CatalogEnums.Source source;

    @Column(name = "source_ref", length = 20)
    private String sourceRef;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected CatalogMake() {
    }

    /** New make created in Motoria by an ADMIN (or approved from a pending name). */
    public static CatalogMake create(String code, String name, String vehicleTypes) {
        CatalogMake make = new CatalogMake();
        make.code = Objects.requireNonNull(code);
        make.name = Objects.requireNonNull(name);
        make.vehicleTypes = Objects.requireNonNull(vehicleTypes);
        make.source = CatalogEnums.Source.MOTORIA;
        make.active = true;
        return make;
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

    public String getName() {
        return name;
    }

    public String getManufacturerCode() {
        return manufacturerCode;
    }

    public String getVehicleTypes() {
        return vehicleTypes;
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
