package ai.motoria.parts.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/** Factory tire size of a make and model in a range of years (reference to suggest the size from a listing). */
@Entity
@Table(name = "fitment", schema = "parts")
public class TireFitment extends AuditableEntity {

    @Id
    private UUID id;

    @Column(name = "make", nullable = false, length = 60)
    private String make;

    @Column(name = "model", nullable = false, length = 80)
    private String model;

    @Column(name = "year_from", nullable = false)
    private int yearFrom;

    @Column(name = "year_to", nullable = false)
    private int yearTo;

    @Column(name = "tire_size", nullable = false, length = 12)
    private String tireSize;

    protected TireFitment() {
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

    public String getTireSize() {
        return tireSize;
    }
}
