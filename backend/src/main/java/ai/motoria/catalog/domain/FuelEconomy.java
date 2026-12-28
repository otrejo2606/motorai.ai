package ai.motoria.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Reference fuel consumption of a make, model, year and variant ({@code catalog.fuel_economy}, V123). Reference data
 * loaded by the repeatable migration {@code db/reference/R__consumo_referencia_epa.sql} from the public data of the US
 * EPA: laboratory figures of an equivalent version, never «the figure of the manufacturer» for Costa Rica. Read only.
 */
@Entity
@Immutable
@Table(name = "fuel_economy", schema = "catalog")
public class FuelEconomy {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "make_code", nullable = false, length = 60)
    private String makeCode;

    @Column(name = "model_key", nullable = false, length = 80)
    private String modelKey;

    @Column(name = "model_year", nullable = false)
    private int modelYear;

    @Column(name = "displacement_cc")
    private Integer displacementCc;

    @Column(name = "fuel_type", nullable = false, length = 20)
    private String fuelType;

    @Column(name = "transmission", length = 12)
    private String transmission;

    @Column(name = "drive_type", length = 4)
    private String driveType;

    @Column(name = "city_kml", precision = 5, scale = 1)
    private BigDecimal cityKml;

    @Column(name = "highway_kml", precision = 5, scale = 1)
    private BigDecimal highwayKml;

    @Column(name = "combined_kml", precision = 5, scale = 1)
    private BigDecimal combinedKml;

    @Column(name = "kwh_per_100km", precision = 5, scale = 1)
    private BigDecimal kwhPer100Km;

    @Column(name = "samples", nullable = false)
    private int samples;

    @Column(name = "source", nullable = false, length = 20)
    private String source;

    @Column(name = "source_ref", nullable = false, length = 120)
    private String sourceRef;

    protected FuelEconomy() {
    }

    public UUID getId() {
        return id;
    }

    public String getMakeCode() {
        return makeCode;
    }

    public String getModelKey() {
        return modelKey;
    }

    public int getModelYear() {
        return modelYear;
    }

    public Integer getDisplacementCc() {
        return displacementCc;
    }

    public String getFuelType() {
        return fuelType;
    }

    public String getTransmission() {
        return transmission;
    }

    public String getDriveType() {
        return driveType;
    }

    public BigDecimal getCityKml() {
        return cityKml;
    }

    public BigDecimal getHighwayKml() {
        return highwayKml;
    }

    public BigDecimal getCombinedKml() {
        return combinedKml;
    }

    public BigDecimal getKwhPer100Km() {
        return kwhPer100Km;
    }

    public int getSamples() {
        return samples;
    }

    public String getSource() {
        return source;
    }

    public String getSourceRef() {
        return sourceRef;
    }

    /** The values of the row, for {@link FuelEconomyMatcher}. */
    public FuelEconomyMatcher.Row toRow() {
        return new FuelEconomyMatcher.Row(modelKey, modelYear, displacementCc, fuelType, transmission, driveType,
                cityKml, highwayKml, combinedKml, kwhPer100Km, source, sourceRef);
    }
}
