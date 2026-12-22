package ai.motoria.partner.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Partner of the network (car wash, workshop, photo center), F2 design D3 and D7. Only an ADMIN approves it, and only
 * with verified documents and protocol training; only an ACTIVE partner receives appointments.
 */
@Entity
@Table(name = "partner", schema = "partner")
public class Partner extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "legal_name", nullable = false, length = 200)
    private String legalName;

    @Column(name = "legal_id", nullable = false, length = 40)
    private String legalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private PartnerKind kind;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "province", nullable = false, length = 40)
    private String province;

    @Column(name = "address", nullable = false, length = 300)
    private String address;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "geofence_radius_m", nullable = false)
    private int geofenceRadiusMeters;

    @Column(name = "phone", nullable = false, length = 30)
    private String phone;

    @Column(name = "email", nullable = false, length = 200)
    private String email;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "services", nullable = false, columnDefinition = "jsonb")
    private List<String> services = new ArrayList<>();

    @Column(name = "daily_capacity", nullable = false)
    private int dailyCapacity;

    @Column(name = "bays", nullable = false)
    private int bays;

    @Column(name = "slot_minutes", nullable = false)
    private int slotMinutes;

    @Column(name = "opening_time", nullable = false)
    private LocalTime openingTime;

    @Column(name = "closing_time", nullable = false)
    private LocalTime closingTime;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "working_days", nullable = false, columnDefinition = "jsonb")
    private List<String> workingDays = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PartnerStatus status;

    @Column(name = "documents_verified", nullable = false)
    private boolean documentsVerified;

    @Column(name = "protocol_trained_at")
    private Instant protocolTrainedAt;

    @Column(name = "approved_by", length = 255)
    private String approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "suspension_reason", length = 500)
    private String suspensionReason;

    @Column(name = "quality_alert", nullable = false)
    private boolean qualityAlert;

    @Column(name = "quality_alert_at")
    private Instant qualityAlertAt;

    @Column(name = "applicant_id", nullable = false)
    private UUID applicantId;

    protected Partner() {
    }

    public static Partner register(UUID applicantId, PartnerProfile profile) {
        Partner partner = new Partner();
        partner.id = UUID.randomUUID();
        partner.applicantId = Objects.requireNonNull(applicantId);
        partner.status = PartnerStatus.PENDING;
        partner.documentsVerified = false;
        partner.qualityAlert = false;
        partner.applyProfile(profile);
        return partner;
    }

    public void applyProfile(PartnerProfile profile) {
        Objects.requireNonNull(profile);
        if (profile.openingTime() == null || profile.closingTime() == null
                || !profile.openingTime().isBefore(profile.closingTime())) {
            throw new IllegalArgumentException("Opening time must be before closing time");
        }
        if (profile.services() == null
                || profile.services().isEmpty() && (profile.kind() == null || !profile.kind().isCarServiceOnly())) {
            throw new IllegalArgumentException("At least one service is required");
        }
        if (profile.workingDays() == null || profile.workingDays().isEmpty()) {
            throw new IllegalArgumentException("At least one working day is required");
        }
        this.legalName = profile.legalName();
        this.legalId = profile.legalId();
        this.kind = profile.kind();
        this.countryCode = profile.countryCode();
        this.province = profile.province();
        this.address = profile.address();
        this.latitude = profile.latitude();
        this.longitude = profile.longitude();
        this.geofenceRadiusMeters = profile.geofenceRadiusMeters();
        this.phone = profile.phone();
        this.email = profile.email();
        this.services = new ArrayList<>(profile.services().stream().distinct().map(Enum::name).toList());
        this.dailyCapacity = profile.dailyCapacity();
        this.bays = profile.bays();
        this.slotMinutes = profile.slotMinutes();
        this.openingTime = profile.openingTime();
        this.closingTime = profile.closingTime();
        this.workingDays = new ArrayList<>(profile.workingDays().stream().distinct().map(Enum::name).toList());
    }

    /**
     * @throws IllegalStateException when documents or training are missing or the partner is not PENDING
     */
    public void approve(boolean documentsVerified, boolean protocolTrained, String approvedBy, Instant now) {
        if (status != PartnerStatus.PENDING) {
            throw new IllegalStateException("Partner must be PENDING but was " + status);
        }
        if (!documentsVerified || !protocolTrained) {
            throw new IllegalArgumentException("Documents and protocol training are required");
        }
        this.documentsVerified = true;
        this.protocolTrainedAt = now;
        this.approvedBy = approvedBy;
        this.approvedAt = now;
        this.status = PartnerStatus.ACTIVE;
        this.suspensionReason = null;
    }

    public void suspend(String reason) {
        if (status != PartnerStatus.ACTIVE) {
            throw new IllegalStateException("Partner must be ACTIVE but was " + status);
        }
        this.status = PartnerStatus.SUSPENDED;
        this.suspensionReason = reason;
    }

    public void reactivate() {
        if (status != PartnerStatus.SUSPENDED) {
            throw new IllegalStateException("Partner must be SUSPENDED but was " + status);
        }
        this.status = PartnerStatus.ACTIVE;
        this.suspensionReason = null;
    }

    /**
     * @return true when the alert was raised now (it was not raised before)
     */
    public boolean raiseQualityAlert(Instant now) {
        if (qualityAlert) {
            return false;
        }
        this.qualityAlert = true;
        this.qualityAlertAt = now;
        return true;
    }

    public void clearQualityAlert() {
        this.qualityAlert = false;
        this.qualityAlertAt = null;
    }

    public boolean isActive() {
        return status == PartnerStatus.ACTIVE;
    }

    public boolean offers(PartnerOffering offering) {
        return services.contains(offering.name());
    }

    public List<PartnerOffering> getServiceList() {
        return services.stream().map(PartnerOffering::valueOf).toList();
    }

    public List<DayOfWeek> getWorkingDayList() {
        return workingDays.stream().map(DayOfWeek::valueOf).toList();
    }

    public UUID getId() {
        return id;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getLegalId() {
        return legalId;
    }

    public PartnerKind getKind() {
        return kind;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getProvince() {
        return province;
    }

    public String getAddress() {
        return address;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public int getGeofenceRadiusMeters() {
        return geofenceRadiusMeters;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public int getDailyCapacity() {
        return dailyCapacity;
    }

    public int getBays() {
        return bays;
    }

    public int getSlotMinutes() {
        return slotMinutes;
    }

    public LocalTime getOpeningTime() {
        return openingTime;
    }

    public LocalTime getClosingTime() {
        return closingTime;
    }

    public PartnerStatus getStatus() {
        return status;
    }

    public boolean isDocumentsVerified() {
        return documentsVerified;
    }

    public Instant getProtocolTrainedAt() {
        return protocolTrainedAt;
    }

    public String getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public String getSuspensionReason() {
        return suspensionReason;
    }

    public boolean isQualityAlert() {
        return qualityAlert;
    }

    public Instant getQualityAlertAt() {
        return qualityAlertAt;
    }

    public UUID getApplicantId() {
        return applicantId;
    }
}
