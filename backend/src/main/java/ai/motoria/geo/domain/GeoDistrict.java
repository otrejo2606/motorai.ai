package ai.motoria.geo.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;

/**
 * A district of Costa Rica (reference data of add-ubicacion-cercania). {@code code} is the official five-digit code
 * (canton code and district number, e.g. {@code 10201}). Only districts with a sourced reference point are loaded.
 */
@Entity
@Immutable
@Table(name = "district", schema = "geo")
public class GeoDistrict {

    @Id
    @Column(name = "code", nullable = false, length = 5)
    private String code;

    @Column(name = "canton_code", nullable = false, length = 3)
    private String cantonCode;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "latitude", nullable = false, precision = 8, scale = 5)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 8, scale = 5)
    private BigDecimal longitude;

    protected GeoDistrict() {
    }

    public String getCode() {
        return code;
    }

    public String getCantonCode() {
        return cantonCode;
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
