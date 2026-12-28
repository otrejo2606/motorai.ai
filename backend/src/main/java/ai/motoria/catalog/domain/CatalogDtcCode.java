package ai.motoria.catalog.domain;

import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.common.port.ObdProtocol;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Trouble code of the catalog (add-lectura-obd, design D1, V83 catalog.dtc_code), by make of the vehicle catalog:
 * OBD-II codes of the standard have no make (generic); the make's own OBD-II codes and every OBD-I code carry the
 * make, optionally for a range of years. One entry per protocol, make, code and range. Deactivated, never deleted.
 */
@Entity
@Table(name = "dtc_code", schema = "catalog")
public class CatalogDtcCode extends AuditableEntity {

    public static final List<String> SYSTEMS = List.of("POWERTRAIN", "CHASSIS", "BODY", "NETWORK");
    public static final List<String> SEVERITIES = List.of("CRITICAL", "HIGH", "MEDIUM", "LOW", "INFO");
    /** OBD-II (EOBD, JOBD): P, B, C or U, a digit 0-3 and three hex digits. */
    public static final Pattern OBD2_CODE = Pattern.compile("[PBCU][0-3][0-9A-F]{3}");
    /** OBD-I: the make's own number of two to four digits. */
    public static final Pattern OBD1_CODE = Pattern.compile("[0-9]{2,4}");

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "protocol", nullable = false, length = 8)
    private ObdProtocol protocol;

    @Column(name = "make_code", length = 40)
    private String makeCode;

    @Column(name = "year_from")
    private Integer yearFrom;

    @Column(name = "year_to")
    private Integer yearTo;

    @Column(name = "code", nullable = false, length = 5)
    private String code;

    @Column(name = "system", length = 12)
    private String system;

    @Column(name = "description_es", nullable = false, length = 300)
    private String descriptionEs;

    @Column(name = "severity", length = 10)
    private String severity;

    @Column(name = "source", nullable = false, length = 120)
    private String source;

    @Column(name = "active", nullable = false)
    private boolean active;

    protected CatalogDtcCode() {
    }

    public static CatalogDtcCode create(ObdProtocol protocol, String makeCode, Integer yearFrom, Integer yearTo,
                                        String code, String system, String descriptionEs, String severity,
                                        String source) {
        CatalogDtcCode entry = new CatalogDtcCode();
        entry.id = UUID.randomUUID();
        entry.protocol = Objects.requireNonNull(protocol);
        entry.makeCode = makeCode;
        entry.yearFrom = yearFrom;
        entry.yearTo = yearTo;
        entry.code = Objects.requireNonNull(code);
        entry.replace(system, descriptionEs, severity, source);
        return entry;
    }

    /** System of an OBD-II code by its letter; null for OBD-I. */
    public static String systemOf(ObdProtocol protocol, String code) {
        if (protocol != ObdProtocol.OBD_II || code == null || code.isEmpty()) {
            return null;
        }
        return switch (code.charAt(0)) {
            case 'P' -> "POWERTRAIN";
            case 'C' -> "CHASSIS";
            case 'B' -> "BODY";
            case 'U' -> "NETWORK";
            default -> null;
        };
    }

    public static boolean validCode(ObdProtocol protocol, String code) {
        return code != null && (protocol == ObdProtocol.OBD_I ? OBD1_CODE : OBD2_CODE).matcher(code).matches();
    }

    /** A new load of the same key replaces the description, the system, the severity and the source. */
    public void replace(String system, String descriptionEs, String severity, String source) {
        this.system = system == null ? systemOf(protocol, code) : system.toUpperCase(Locale.ROOT);
        this.descriptionEs = Objects.requireNonNull(descriptionEs);
        this.severity = severity == null ? null : severity.toUpperCase(Locale.ROOT);
        this.source = Objects.requireNonNull(source);
        this.active = true;
    }

    public void edit(String descriptionEs, String severity, boolean active) {
        this.descriptionEs = Objects.requireNonNull(descriptionEs);
        this.severity = severity == null ? null : severity.toUpperCase(Locale.ROOT);
        this.active = active;
    }

    public void deactivate() {
        this.active = false;
    }

    /** The entry applies to {@code year}; an unknown year accepts every entry. */
    public boolean coversYear(Integer year) {
        if (year == null) {
            return true;
        }
        return (yearFrom == null || year >= yearFrom) && (yearTo == null || year <= yearTo);
    }

    /** true when the entry has a range of years (more specific than one without). */
    public boolean hasYears() {
        return yearFrom != null || yearTo != null;
    }

    public UUID getId() {
        return id;
    }

    public ObdProtocol getProtocol() {
        return protocol;
    }

    public String getMakeCode() {
        return makeCode;
    }

    public Integer getYearFrom() {
        return yearFrom;
    }

    public Integer getYearTo() {
        return yearTo;
    }

    public String getCode() {
        return code;
    }

    public String getSystem() {
        return system;
    }

    public String getDescriptionEs() {
        return descriptionEs;
    }

    public String getSeverity() {
        return severity;
    }

    public String getSource() {
        return source;
    }

    public boolean isActive() {
        return active;
    }
}
