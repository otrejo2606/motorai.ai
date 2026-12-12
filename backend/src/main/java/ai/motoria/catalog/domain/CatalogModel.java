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
 * Model of a make (V41 catalog.model), code {@code <make>.<model>}. Renamed without changing the code; deactivated,
 * never deleted.
 */
@Entity
@Table(name = "model", schema = "catalog")
public class CatalogModel extends AuditableEntity {

    @Id
    @Column(name = "code", nullable = false, length = 120)
    private String code;

    @Column(name = "make_code", nullable = false, length = 40)
    private String makeCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 12)
    private CatalogEnums.VehicleType vehicleType;

    @Column(name = "source_vehicle_type", length = 60)
    private String sourceVehicleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 12)
    private CatalogEnums.Source source;

    @Column(name = "source_ref", length = 20)
    private String sourceRef;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected CatalogModel() {
    }

    public static CatalogModel create(String code, String makeCode, String name, CatalogEnums.VehicleType vehicleType) {
        CatalogModel model = new CatalogModel();
        model.code = Objects.requireNonNull(code);
        model.makeCode = Objects.requireNonNull(makeCode);
        model.name = Objects.requireNonNull(name);
        model.vehicleType = Objects.requireNonNull(vehicleType);
        model.source = CatalogEnums.Source.MOTORIA;
        model.active = true;
        return model;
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

    public String getMakeCode() {
        return makeCode;
    }

    public String getName() {
        return name;
    }

    public CatalogEnums.VehicleType getVehicleType() {
        return vehicleType;
    }

    public String getSourceVehicleType() {
        return sourceVehicleType;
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
