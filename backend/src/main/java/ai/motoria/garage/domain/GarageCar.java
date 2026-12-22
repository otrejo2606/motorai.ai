package ai.motoria.garage.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * A car registered in «Mi Garaje» (add-mi-garaje). Minimum data: the plate, make, model and year from the catalog (or
 * typed when not in the list), an optional nickname and mileage, and the insurance the owner declares. The rules are
 * repeated by CHECK constraints in V78; an invalid change throws {@link IllegalStateException} or
 * {@link IllegalArgumentException}.
 */
@Entity
@Table(name = "car", schema = "garage")
public class GarageCar extends AuditableEntity {

    public static final int MIN_YEAR = 1950;
    public static final int MAX_MILEAGE = 2_000_000;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "plate", nullable = false, length = 12)
    private String plate;

    @Column(name = "plate_key", nullable = false, length = 12)
    private String plateKey;

    @Column(name = "make_code", length = 120)
    private String makeCode;

    @Column(name = "model_code", length = 160)
    private String modelCode;

    @Column(name = "brand", length = 80)
    private String brand;

    @Column(name = "model", length = 120)
    private String model;

    @Column(name = "model_year")
    private Integer modelYear;

    @Column(name = "nickname", length = 40)
    private String nickname;

    @Column(name = "mileage")
    private Integer mileage;

    @Column(name = "insurance_expires_on")
    private LocalDate insuranceExpiresOn;

    @Column(name = "insurer", length = 80)
    private String insurer;

    @Enumerated(EnumType.STRING)
    @Column(name = "insurance_status", length = 10)
    private InsuranceStatus insuranceStatus;

    @Column(name = "policy_number", length = 60)
    private String policyNumber;

    @Column(name = "policy_starts_on")
    private LocalDate policyStartsOn;

    @Column(name = "insurance_verified_at")
    private Instant insuranceVerifiedAt;

    @Column(name = "insurance_verified_by", length = 255)
    private String insuranceVerifiedBy;

    /** add-marketplace-accesorios: tire size the owner keeps for the car, canonical (225/55R18). */
    @Column(name = "tire_size", length = 12)
    private String tireSize;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected GarageCar() {
    }

    public static GarageCar register(UUID ownerId, String countryCode, String plate) {
        GarageCar car = new GarageCar();
        car.id = UUID.randomUUID();
        car.ownerId = Objects.requireNonNull(ownerId);
        car.countryCode = Objects.requireNonNull(countryCode);
        car.changePlate(plate);
        return car;
    }

    /**
     * @return true when the key of the plate changed (its reports belong to another car and are linked again); writing
     * the same plate with or without a dash only updates how it is shown
     */
    public boolean changePlate(String value) {
        String normalized = GaragePlate.normalize(value);
        if (!GaragePlate.isValid(normalized)) {
            throw new IllegalArgumentException("Invalid plate");
        }
        String key = GaragePlate.key(normalized);
        boolean changed = !key.equals(plateKey);
        plate = normalized;
        plateKey = key;
        return changed;
    }

    public void describe(String makeCode, String modelCode, String brand, String model, Integer modelYear,
                         String nickname, Integer mileage, int maxYear) {
        if (modelYear != null && (modelYear < MIN_YEAR || modelYear > maxYear)) {
            throw new IllegalArgumentException("Invalid year");
        }
        if (mileage != null && (mileage < 0 || mileage > MAX_MILEAGE)) {
            throw new IllegalArgumentException("Invalid mileage");
        }
        this.makeCode = blankToNull(makeCode);
        this.modelCode = this.makeCode == null ? null : blankToNull(modelCode);
        this.brand = blankToNull(brand);
        this.model = blankToNull(model);
        this.modelYear = modelYear;
        this.nickname = blankToNull(nickname);
        this.mileage = mileage;
    }

    /** add-marketplace-accesorios: the tire size of the car (or none); an invalid size throws. */
    public void changeTireSize(String value) {
        if (value == null || value.isBlank()) {
            this.tireSize = null;
            return;
        }
        this.tireSize = ai.motoria.common.domain.TireSize.parse(value)
                .orElseThrow(() -> new IllegalArgumentException("Invalid tire size")).code();
    }

    public String getTireSize() {
        return tireSize;
    }

    /** What the owner declares. Any change goes back to DECLARED: only the backoffice verifies a policy. */
    public void declareInsurance(LocalDate expiresOn, String insurer) {
        this.insuranceExpiresOn = Objects.requireNonNull(expiresOn);
        this.insurer = blankToNull(insurer);
        this.insuranceStatus = InsuranceStatus.DECLARED;
        this.policyNumber = null;
        this.policyStartsOn = null;
        this.insuranceVerifiedAt = null;
        this.insuranceVerifiedBy = null;
    }

    public void clearInsurance() {
        this.insuranceExpiresOn = null;
        this.insurer = null;
        this.insuranceStatus = null;
        this.policyNumber = null;
        this.policyStartsOn = null;
        this.insuranceVerifiedAt = null;
        this.insuranceVerifiedBy = null;
    }

    /** Backoffice: number and dates checked against the issued document. */
    public void verifyInsurance(String policyNumber, LocalDate startsOn, LocalDate expiresOn, String insurer,
                                String verifiedBy, Instant now) {
        if (policyNumber == null || policyNumber.isBlank() || startsOn == null || expiresOn == null) {
            throw new IllegalArgumentException("A verified policy needs its number and dates");
        }
        if (!startsOn.isBefore(expiresOn)) {
            throw new IllegalArgumentException("The policy must start before it expires");
        }
        this.policyNumber = policyNumber.strip();
        this.policyStartsOn = startsOn;
        this.insuranceExpiresOn = expiresOn;
        if (insurer != null && !insurer.isBlank()) {
            this.insurer = insurer.strip();
        }
        this.insuranceStatus = InsuranceStatus.VERIFIED;
        this.insuranceVerifiedAt = Objects.requireNonNull(now);
        this.insuranceVerifiedBy = Objects.requireNonNull(verifiedBy);
    }

    /** «Vigente» only for a verified policy that has not expired. */
    public boolean insuranceCurrent(LocalDate today) {
        return insuranceStatus == InsuranceStatus.VERIFIED && insuranceExpiresOn != null
                && !insuranceExpiresOn.isBefore(today);
    }

    public boolean belongsTo(UUID userId) {
        return ownerId.equals(userId);
    }

    /** Name in reminders: the nickname, otherwise make, model and plate. */
    public String label() {
        if (nickname != null) {
            return nickname + " (" + plate + ")";
        }
        StringBuilder text = new StringBuilder();
        if (brand != null) {
            text.append(brand).append(' ');
        }
        if (model != null) {
            text.append(model).append(' ');
        }
        return text.append(plate).toString();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getPlate() {
        return plate;
    }

    public String getPlateKey() {
        return plateKey;
    }

    public String getMakeCode() {
        return makeCode;
    }

    public String getModelCode() {
        return modelCode;
    }

    public String getBrand() {
        return brand;
    }

    public String getModel() {
        return model;
    }

    public Integer getModelYear() {
        return modelYear;
    }

    public String getNickname() {
        return nickname;
    }

    public Integer getMileage() {
        return mileage;
    }

    public LocalDate getInsuranceExpiresOn() {
        return insuranceExpiresOn;
    }

    public String getInsurer() {
        return insurer;
    }

    public InsuranceStatus getInsuranceStatus() {
        return insuranceStatus;
    }

    public String getPolicyNumber() {
        return policyNumber;
    }

    public LocalDate getPolicyStartsOn() {
        return policyStartsOn;
    }

    public Instant getInsuranceVerifiedAt() {
        return insuranceVerifiedAt;
    }

    public String getInsuranceVerifiedBy() {
        return insuranceVerifiedBy;
    }
}
