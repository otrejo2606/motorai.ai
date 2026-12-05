package ai.motoria.inspection.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Odometer history of a plate in Motoria (F2 design D6). One row per inspection and source; {@code confirmed} becomes
 * true when the inspection closes with a decision, and only confirmed readings feed the rollback rule.
 */
@Entity
@Table(name = "odometer_reading", schema = "inspection")
public class OdometerReading extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "plate", nullable = false, length = 20)
    private String plate;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "inspection_id", nullable = false)
    private UUID inspectionId;

    @Column(name = "reading_km", nullable = false)
    private int readingKm;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private ReadingSource source;

    @Column(name = "confirmed", nullable = false)
    private boolean confirmed;

    @Column(name = "observed_at", nullable = false)
    private Instant observedAt;

    protected OdometerReading() {
    }

    public static OdometerReading record(Inspection inspection, int readingKm, ReadingSource source, Instant now) {
        OdometerReading reading = new OdometerReading();
        reading.id = UUID.randomUUID();
        reading.countryCode = inspection.getCountryCode();
        reading.plate = inspection.getPlate();
        reading.vehicleId = inspection.getVehicleId();
        reading.inspectionId = inspection.getId();
        reading.readingKm = readingKm;
        reading.source = Objects.requireNonNull(source);
        reading.confirmed = false;
        reading.observedAt = now;
        return reading;
    }

    public void update(int readingKm, Instant now) {
        this.readingKm = readingKm;
        this.observedAt = now;
    }

    public void confirm() {
        this.confirmed = true;
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getPlate() {
        return plate;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public int getReadingKm() {
        return readingKm;
    }

    public ReadingSource getSource() {
        return source;
    }

    public boolean isConfirmed() {
        return confirmed;
    }

    public Instant getObservedAt() {
        return observedAt;
    }
}
