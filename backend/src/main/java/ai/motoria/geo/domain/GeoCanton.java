package ai.motoria.geo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;

/**
 * A canton of Costa Rica (reference data of add-ubicacion-cercania, loaded by migration; never written by the API).
 * {@code code} is the official three-digit code of the División Territorial Administrativa (province digit and canton
 * number, e.g. {@code 102} Escazú). The coordinates are an approximate reference point, see ATTRIBUTION.md.
 */
@Entity
@Immutable
@Table(name = "canton", schema = "geo")
public class GeoCanton {

    @Id
    @Column(name = "code", nullable = false, length = 3)
    private String code;

    @Column(name = "province", nullable = false, length = 20)
    private String province;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "latitude", nullable = false, precision = 8, scale = 5)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 8, scale = 5)
    private BigDecimal longitude;

    protected GeoCanton() {
    }

    public String getCode() {
        return code;
    }

    public String getProvince() {
        return province;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }
}
