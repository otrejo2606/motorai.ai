package ai.motoria.parts.domain;

import ai.motoria.common.domain.TireSize;
import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.UUID;

/**
 * Wheel data of a catalog model in a range of years (add-accesorios-compatibles), kept by the backoffice: bolt pattern,
 * center bore, factory offset range and, when the car itself does not say, the factory drivetrain, body type and tire
 * size. It is what the compatibility engine compares the wheels and tires of the marketplace with.
 */
@Entity
@Table(name = "wheel_spec", schema = "parts")
public class WheelSpec extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "make", nullable = false, length = 120)
    private String make;

    @Column(name = "model", nullable = false, length = 160)
    private String model;

    @Column(name = "year_from", nullable = false)
    private int yearFrom;

    @Column(name = "year_to", nullable = false)
    private int yearTo;

    @Column(name = "bolt_count", nullable = false)
    private int boltCount;

    @Column(name = "pcd_mm", nullable = false, precision = 5, scale = 1)
    private BigDecimal pcdMm;

    @Column(name = "center_bore_mm", precision = 5, scale = 1)
    private BigDecimal centerBoreMm;

    @Column(name = "offset_min")
    private Integer offsetMin;

    @Column(name = "offset_max")
    private Integer offsetMax;

    @Column(name = "drivetrain", length = 16)
    private String drivetrain;

    @Column(name = "body_type", length = 30)
    private String bodyType;

    @Column(name = "tire_size", length = 12)
    private String tireSize;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected WheelSpec() {
    }

    /** What the backoffice writes. */
    public record Data(String make, String model, int yearFrom, int yearTo, String boltPattern,
                       BigDecimal centerBoreMm, Integer offsetMin, Integer offsetMax, String drivetrain,
                       String bodyType, String tireSize) {
    }

    public static WheelSpec create(Data data) {
        WheelSpec spec = new WheelSpec();
        spec.id = UUID.randomUUID();
        spec.update(data);
        return spec;
    }

    /** @throws IllegalArgumentException with the name of the invalid field */
    public void update(Data data) {
        VehicleFit fit = new VehicleFit(data.make(), data.model(), data.yearFrom(), data.yearTo());
        if (fit.model() == null) {
            throw new IllegalArgumentException("model");
        }
        BoltPattern pattern = BoltPattern.parse(data.boltPattern())
                .orElseThrow(() -> new IllegalArgumentException("boltPattern"));
        if (data.centerBoreMm() != null && (data.centerBoreMm().compareTo(new BigDecimal("40")) < 0
                || data.centerBoreMm().compareTo(new BigDecimal("200")) > 0)) {
            throw new IllegalArgumentException("centerBore");
        }
        if (data.offsetMin() != null && (data.offsetMin() < -80 || data.offsetMin() > 80)
                || data.offsetMax() != null && (data.offsetMax() < -80 || data.offsetMax() > 80)
                || data.offsetMin() != null && data.offsetMax() != null && data.offsetMin() > data.offsetMax()) {
            throw new IllegalArgumentException("offset");
        }
        String drive = data.drivetrain() == null || data.drivetrain().isBlank() ? null
                : data.drivetrain().strip().toUpperCase(Locale.ROOT);
        if (drive != null && !DriveRequirement.DRIVETRAINS.contains(drive)) {
            throw new IllegalArgumentException("drivetrain");
        }
        String body = data.bodyType() == null || data.bodyType().isBlank() ? null
                : data.bodyType().strip().toUpperCase(Locale.ROOT);
        if (body != null && !body.matches("[A-Z_]{2,30}")) {
            throw new IllegalArgumentException("bodyType");
        }
        String size = null;
        if (data.tireSize() != null && !data.tireSize().isBlank()) {
            size = TireSize.parse(data.tireSize()).map(TireSize::code)
                    .orElseThrow(() -> new IllegalArgumentException("tireSize"));
        }
        this.make = fit.make();
        this.model = fit.model();
        this.yearFrom = data.yearFrom();
        this.yearTo = data.yearTo();
        this.boltCount = pattern.bolts();
        this.pcdMm = pattern.pcd();
        this.centerBoreMm = data.centerBoreMm() == null ? null : data.centerBoreMm().setScale(1, RoundingMode.HALF_UP);
        this.offsetMin = data.offsetMin();
        this.offsetMax = data.offsetMax();
        this.drivetrain = drive;
        this.bodyType = body;
        this.tireSize = size;
    }

    public boolean covers(Integer year) {
        return year == null || year >= yearFrom && year <= yearTo;
    }

    public BoltPattern boltPattern() {
        return new BoltPattern(boltCount, pcdMm);
    }

    public UUID getId() {
        return id;
    }

    public String getMake() {
        return make;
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

    public BigDecimal getCenterBoreMm() {
        return centerBoreMm;
    }

    public Integer getOffsetMin() {
        return offsetMin;
    }

    public Integer getOffsetMax() {
        return offsetMax;
    }

    public String getDrivetrain() {
        return drivetrain;
    }

    public String getBodyType() {
        return bodyType;
    }

    public String getTireSize() {
        return tireSize;
    }
}
