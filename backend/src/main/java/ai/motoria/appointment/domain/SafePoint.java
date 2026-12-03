package ai.motoria.appointment.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Safe point of Motoria where buyer and seller meet to see the vehicle (add-citas-y-compraventa, design D2). Managed by
 * an ADMIN from the backoffice; no coordinates. An inactive point keeps its past appointments but takes no new ones.
 */
@Entity
@Table(name = "safe_point", schema = "appointment")
public class SafePoint extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "province", nullable = false, length = 20)
    private Province province;

    @Column(name = "canton", nullable = false, length = 80)
    private String canton;

    @Column(name = "address", nullable = false, length = 500)
    private String address;

    /** Windows as "MONDAY 08:00 17:00" ({@link WeeklyWindow#toStored()}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "opening_hours", nullable = false, columnDefinition = "jsonb")
    private List<String> openingHours = new ArrayList<>();

    @Column(name = "active", nullable = false)
    private boolean active;

    protected SafePoint() {
    }

    public static SafePoint create(String countryCode, String name, Province province, String canton, String address,
                                   List<WeeklyWindow> hours, boolean active) {
        SafePoint point = new SafePoint();
        point.id = UUID.randomUUID();
        point.countryCode = Objects.requireNonNull(countryCode);
        point.update(name, province, canton, address, hours, active);
        return point;
    }

    public void update(String name, Province province, String canton, String address, List<WeeklyWindow> hours,
                       boolean active) {
        this.name = Objects.requireNonNull(name);
        this.province = Objects.requireNonNull(province);
        this.canton = Objects.requireNonNull(canton);
        this.address = Objects.requireNonNull(address);
        List<String> stored = new ArrayList<>();
        hours.stream()
                .sorted(Comparator.comparing(WeeklyWindow::day).thenComparing(WeeklyWindow::startsAt))
                .forEach(window -> stored.add(window.toStored()));
        this.openingHours = stored;
        this.active = active;
    }

    /** Opening hours; unreadable stored entries are ignored. */
    public List<WeeklyWindow> hours() {
        return openingHours.stream()
                .map(WeeklyWindow::fromStored)
                .flatMap(Optional::stream)
                .toList();
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getName() {
        return name;
    }

    public Province getProvince() {
        return province;
    }

    public String getCanton() {
        return canton;
    }

    public String getAddress() {
        return address;
    }

    public boolean isActive() {
        return active;
    }
}
