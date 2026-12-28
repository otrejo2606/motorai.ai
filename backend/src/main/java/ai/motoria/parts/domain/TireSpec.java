package ai.motoria.parts.domain;

import ai.motoria.common.domain.TireSize;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Data of a tire (add-marketplace-accesorios): size (width/profile/rim), load index, speed index, use and year of
 * manufacture from the DOT code. Other categories will keep their own data in their own columns.
 */
@Embeddable
public class TireSpec {

    public static final Set<String> SPEED_INDEXES = Set.of("L", "M", "N", "P", "Q", "R", "S", "T", "U", "H", "V",
            "W", "Y", "Z");
    public static final int MIN_LOAD_INDEX = 60;
    public static final int MAX_LOAD_INDEX = 130;
    public static final int MIN_DOT_YEAR = 2015;

    @Column(name = "tire_width")
    private Integer width;

    @Column(name = "tire_profile")
    private Integer profile;

    @Column(name = "tire_rim")
    private Integer rim;

    @Column(name = "tire_load_index")
    private Integer loadIndex;

    @Column(name = "tire_speed_index", length = 2)
    private String speedIndex;

    @Enumerated(EnumType.STRING)
    @Column(name = "tire_usage", length = 2)
    private TireUsage usage;

    @Column(name = "tire_dot_year")
    private Integer dotYear;

    protected TireSpec() {
    }

    /**
     * @param maxDotYear latest year of manufacture accepted (the current year)
     * @throws IllegalArgumentException with the name of the invalid field as message
     */
    public static TireSpec of(TireSize size, Integer loadIndex, String speedIndex, TireUsage usage, Integer dotYear,
                              int maxDotYear) {
        TireSpec spec = new TireSpec();
        Objects.requireNonNull(size, "size");
        spec.width = size.width();
        spec.profile = size.profile();
        spec.rim = size.rim();
        if (loadIndex != null && (loadIndex < MIN_LOAD_INDEX || loadIndex > MAX_LOAD_INDEX)) {
            throw new IllegalArgumentException("loadIndex");
        }
        spec.loadIndex = loadIndex;
        String speed = speedIndex == null || speedIndex.isBlank() ? null : speedIndex.strip().toUpperCase(Locale.ROOT);
        if (speed != null && !SPEED_INDEXES.contains(speed)) {
            throw new IllegalArgumentException("speedIndex");
        }
        spec.speedIndex = speed;
        if (usage == null) {
            throw new IllegalArgumentException("usage");
        }
        spec.usage = usage;
        if (dotYear != null && (dotYear < MIN_DOT_YEAR || dotYear > maxDotYear)) {
            throw new IllegalArgumentException("dotYear");
        }
        spec.dotYear = dotYear;
        return spec;
    }

    public TireSize size() {
        return new TireSize(width, profile, rim);
    }

    /** «98V», «98» or «V»; empty without both. */
    public String serviceDescription() {
        return (loadIndex == null ? "" : String.valueOf(loadIndex)) + (speedIndex == null ? "" : speedIndex);
    }

    public Integer getWidth() {
        return width;
    }

    public Integer getProfile() {
        return profile;
    }

    public Integer getRim() {
        return rim;
    }

    public Integer getLoadIndex() {
        return loadIndex;
    }

    public String getSpeedIndex() {
        return speedIndex;
    }

    public TireUsage getUsage() {
        return usage;
    }

    public Integer getDotYear() {
        return dotYear;
    }
}
