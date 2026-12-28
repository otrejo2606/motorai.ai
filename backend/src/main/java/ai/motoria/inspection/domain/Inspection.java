package ai.motoria.inspection.domain;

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
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Inspection of a listing (F2 design D1 and D3). The state machine lives here; the rules that compute the level are
 * the pure policies of this package.
 */
@Entity
@Table(name = "inspection", schema = "inspection")
public class Inspection extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "vehicle_id", nullable = false)
    private UUID vehicleId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "plate", nullable = false, length = 20)
    private String plate;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false, length = 20)
    private InspectionMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private InspectionStatus status;

    @Column(name = "declared_mileage")
    private Integer declaredMileage;

    @Column(name = "accepted_fee", precision = 12, scale = 2)
    private BigDecimal acceptedFee;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "appointment_id")
    private UUID appointmentId;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "checked_in_by")
    private UUID checkedInBy;

    @Column(name = "capture_started_at")
    private Instant captureStartedAt;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "partner_seal", nullable = false)
    private boolean partnerSeal;

    @Column(name = "ai_inference_id")
    private UUID aiInferenceId;

    @Column(name = "ai_provider", length = 60)
    private String aiProvider;

    @Column(name = "ai_model", length = 120)
    private String aiModel;

    @Column(name = "ai_prompt_version", length = 40)
    private String aiPromptVersion;

    @Column(name = "ai_confidence", precision = 5, scale = 4)
    private BigDecimal aiConfidence;

    @Column(name = "analyzed_at")
    private Instant analyzedAt;

    @Column(name = "odometer_km")
    private Integer odometerKm;

    @Column(name = "odometer_confidence", precision = 5, scale = 4)
    private BigDecimal odometerConfidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "odometer_source", length = 20)
    private ReadingSource odometerSource;

    @Column(name = "vin_observed", length = 40)
    private String vinObserved;

    @Column(name = "vin_confidence", precision = 5, scale = 4)
    private BigDecimal vinConfidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "vin_match", length = 20)
    private MatchResult vinMatch;

    @Column(name = "plate_observed", length = 20)
    private String plateObserved;

    @Column(name = "plate_confidence", precision = 5, scale = 4)
    private BigDecimal plateConfidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "plate_match", length = 20)
    private MatchResult plateMatch;

    @Column(name = "color_observed", length = 40)
    private String colorObserved;

    @Column(name = "color_confidence", precision = 5, scale = 4)
    private BigDecimal colorConfidence;

    @Enumerated(EnumType.STRING)
    @Column(name = "color_match", length = 20)
    private MatchResult colorMatch;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_level", length = 30)
    private InspectionLevel proposedLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "max_level", length = 30)
    private InspectionLevel maxLevel;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "review_reasons", nullable = false, columnDefinition = "jsonb")
    private List<String> reviewReasons = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "final_level", length = 30)
    private InspectionLevel finalLevel;

    @Column(name = "reviewer", length = 255)
    private String reviewer;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "decision_notes", length = 1000)
    private String decisionNotes;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    protected Inspection() {
    }

    public static Inspection open(UUID listingId, UUID vehicleId, UUID sellerId, String countryCode, String plate,
                                  InspectionMode mode, Integer declaredMileage, BigDecimal acceptedFee, String currency,
                                  Instant now) {
        Inspection inspection = new Inspection();
        inspection.id = UUID.randomUUID();
        inspection.listingId = Objects.requireNonNull(listingId);
        inspection.vehicleId = Objects.requireNonNull(vehicleId);
        inspection.sellerId = Objects.requireNonNull(sellerId);
        inspection.countryCode = Objects.requireNonNull(countryCode);
        inspection.plate = Objects.requireNonNull(plate);
        inspection.mode = Objects.requireNonNull(mode);
        inspection.declaredMileage = declaredMileage;
        inspection.acceptedFee = acceptedFee;
        inspection.currency = currency;
        inspection.partnerSeal = false;
        if (mode == InspectionMode.REMOTE) {
            inspection.status = InspectionStatus.ANALYZING;
            inspection.submittedAt = now;
        } else {
            inspection.status = InspectionStatus.AWAITING_APPOINTMENT;
        }
        return inspection;
    }

    /**
     * add-cobros-motoria: an inspection with a fee is opened waiting for its payment; nothing is analysed or booked
     * before {@link #markPaid}.
     */
    public static Inspection openAwaitingPayment(UUID listingId, UUID vehicleId, UUID sellerId, String countryCode,
                                                 String plate, InspectionMode mode, Integer declaredMileage,
                                                 BigDecimal fee, String currency, Instant now) {
        Inspection inspection = open(listingId, vehicleId, sellerId, countryCode, plate, mode, declaredMileage,
                Objects.requireNonNull(fee), Objects.requireNonNull(currency), now);
        inspection.status = InspectionStatus.AWAITING_PAYMENT;
        inspection.submittedAt = null;
        return inspection;
    }

    public void attachCharge(UUID chargeId) {
        ensure(status == InspectionStatus.AWAITING_PAYMENT && this.chargeId == null, "attach a charge");
        this.chargeId = Objects.requireNonNull(chargeId);
    }

    /**
     * The fee is paid: REMOTE goes to the analysis, PARTNER waits for its appointment.
     *
     * @return false if the inspection no longer waits for this charge (for example the seller cancelled it)
     */
    public boolean markPaid(UUID paidCharge, Instant now) {
        if (status != InspectionStatus.AWAITING_PAYMENT || !paidCharge.equals(chargeId)) {
            return false;
        }
        if (mode == InspectionMode.REMOTE) {
            status = InspectionStatus.ANALYZING;
            submittedAt = now;
        } else {
            status = InspectionStatus.AWAITING_APPOINTMENT;
        }
        return true;
    }

    public void cancelUnpaid(UUID unpaidCharge) {
        if (status == InspectionStatus.AWAITING_PAYMENT && unpaidCharge.equals(chargeId)) {
            status = InspectionStatus.CANCELLED;
        }
    }

    public void schedule(UUID partnerId, UUID appointmentId, Instant startsAt) {
        ensure(status == InspectionStatus.AWAITING_APPOINTMENT, "schedule");
        this.partnerId = Objects.requireNonNull(partnerId);
        this.appointmentId = Objects.requireNonNull(appointmentId);
        this.scheduledAt = Objects.requireNonNull(startsAt);
        this.status = InspectionStatus.SCHEDULED;
    }

    /**
     * Back to AWAITING_APPOINTMENT after the seller cancels the appointment or the seller did not show up.
     */
    public void unschedule() {
        ensure(status == InspectionStatus.SCHEDULED, "unschedule");
        this.partnerId = null;
        this.appointmentId = null;
        this.scheduledAt = null;
        this.status = InspectionStatus.AWAITING_APPOINTMENT;
    }

    public void startCapture(UUID operatorId, Instant now) {
        ensure(status == InspectionStatus.SCHEDULED, "start the capture");
        this.checkedInBy = Objects.requireNonNull(operatorId);
        this.captureStartedAt = now;
        this.status = InspectionStatus.CAPTURING;
    }

    public void submitCapture(Instant now) {
        ensure(status == InspectionStatus.CAPTURING, "submit the capture");
        this.submittedAt = now;
        this.status = InspectionStatus.ANALYZING;
    }

    /**
     * The seller may cancel before the photos are submitted.
     */
    public void cancel() {
        ensure(status == InspectionStatus.AWAITING_PAYMENT || status == InspectionStatus.AWAITING_APPOINTMENT
                || status == InspectionStatus.SCHEDULED, "cancel");
        this.status = InspectionStatus.CANCELLED;
    }

    public boolean isWaitingForAnalysis() {
        return status == InspectionStatus.ANALYZING && analyzedAt == null;
    }

    public void recordAiAnalysis(UUID inferenceId, String provider, String model, String promptVersion, double confidence,
                                 Instant now) {
        ensure(status == InspectionStatus.ANALYZING, "record the analysis");
        this.aiInferenceId = inferenceId;
        this.aiProvider = provider;
        this.aiModel = model;
        this.aiPromptVersion = promptVersion;
        this.aiConfidence = scale(confidence);
        this.analyzedAt = now;
    }

    public void recordOdometer(Integer km, Double confidence, ReadingSource source) {
        this.odometerKm = km;
        this.odometerConfidence = confidence == null ? null : scale(confidence);
        this.odometerSource = km == null ? null : source;
    }

    public void recordVin(String observed, Double confidence, MatchResult match) {
        this.vinObserved = observed;
        this.vinConfidence = confidence == null ? null : scale(confidence);
        this.vinMatch = match;
    }

    public void recordPlate(String observed, Double confidence, MatchResult match) {
        this.plateObserved = observed;
        this.plateConfidence = confidence == null ? null : scale(confidence);
        this.plateMatch = match;
    }

    public void recordColor(String observed, Double confidence, MatchResult match) {
        this.colorObserved = observed;
        this.colorConfidence = confidence == null ? null : scale(confidence);
        this.colorMatch = match;
    }

    public void applyEvaluation(InspectionLevel maxLevel, List<String> reviewReasons, boolean partnerSeal) {
        this.maxLevel = Objects.requireNonNull(maxLevel);
        this.proposedLevel = maxLevel;
        this.reviewReasons = new ArrayList<>(reviewReasons);
        this.partnerSeal = partnerSeal;
    }

    public void sendToReview() {
        ensure(status == InspectionStatus.ANALYZING, "send to review");
        this.status = InspectionStatus.IN_REVIEW;
    }

    /**
     * Automatic closing, only when no review reason exists and the default manual review is off.
     */
    public void completeAutomatically(Instant now) {
        ensure(status == InspectionStatus.ANALYZING && reviewReasons.isEmpty(), "complete automatically");
        close(proposedLevel, null, null, now);
    }

    /**
     * @throws IllegalArgumentException when the level is above the maximum allowed by the rules
     */
    public void approve(InspectionLevel level, String reviewer, String notes, Instant now) {
        ensure(status == InspectionStatus.IN_REVIEW, "approve");
        Objects.requireNonNull(level);
        if (level == InspectionLevel.NOT_CERTIFIED || maxLevel == null || level.isAbove(maxLevel)) {
            throw new IllegalArgumentException("Level " + level + " is above the maximum " + maxLevel);
        }
        close(level, reviewer, notes, now);
    }

    public void reject(String reason, String reviewer, Instant now) {
        ensure(status == InspectionStatus.IN_REVIEW, "reject");
        this.finalLevel = InspectionLevel.NOT_CERTIFIED;
        this.rejectionReason = reason;
        this.reviewer = reviewer;
        this.decidedAt = now;
        this.status = InspectionStatus.REJECTED;
    }

    /**
     * The analyst asks for a new analysis (for example after the model failed).
     */
    public void reanalyze(Instant now) {
        ensure(status == InspectionStatus.IN_REVIEW, "reanalyze");
        this.analyzedAt = null;
        this.submittedAt = now;
        this.status = InspectionStatus.ANALYZING;
    }

    private void close(InspectionLevel level, String reviewer, String notes, Instant now) {
        this.finalLevel = level;
        this.reviewer = reviewer;
        this.decisionNotes = notes;
        this.decidedAt = now;
        this.status = level == InspectionLevel.NOT_CERTIFIED ? InspectionStatus.REJECTED : InspectionStatus.COMPLETED;
    }

    public boolean involves(UUID userId) {
        return userId != null && (userId.equals(sellerId) || userId.equals(checkedInBy));
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " an inspection in state " + status);
        }
    }

    private static BigDecimal scale(double value) {
        double bounded = Math.max(0.0, Math.min(1.0, value));
        return BigDecimal.valueOf(bounded).setScale(4, RoundingMode.HALF_UP);
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getPlate() {
        return plate;
    }

    public InspectionMode getMode() {
        return mode;
    }

    public InspectionStatus getStatus() {
        return status;
    }

    public Integer getDeclaredMileage() {
        return declaredMileage;
    }

    public BigDecimal getAcceptedFee() {
        return acceptedFee;
    }

    public String getCurrency() {
        return currency;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getAppointmentId() {
        return appointmentId;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public UUID getCheckedInBy() {
        return checkedInBy;
    }

    public Instant getCaptureStartedAt() {
        return captureStartedAt;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public boolean isPartnerSeal() {
        return partnerSeal;
    }

    public UUID getAiInferenceId() {
        return aiInferenceId;
    }

    public String getAiProvider() {
        return aiProvider;
    }

    public String getAiModel() {
        return aiModel;
    }

    public String getAiPromptVersion() {
        return aiPromptVersion;
    }

    public BigDecimal getAiConfidence() {
        return aiConfidence;
    }

    public Instant getAnalyzedAt() {
        return analyzedAt;
    }

    public Integer getOdometerKm() {
        return odometerKm;
    }

    public BigDecimal getOdometerConfidence() {
        return odometerConfidence;
    }

    public ReadingSource getOdometerSource() {
        return odometerSource;
    }

    public String getVinObserved() {
        return vinObserved;
    }

    public BigDecimal getVinConfidence() {
        return vinConfidence;
    }

    public MatchResult getVinMatch() {
        return vinMatch;
    }

    public String getPlateObserved() {
        return plateObserved;
    }

    public BigDecimal getPlateConfidence() {
        return plateConfidence;
    }

    public MatchResult getPlateMatch() {
        return plateMatch;
    }

    public String getColorObserved() {
        return colorObserved;
    }

    public BigDecimal getColorConfidence() {
        return colorConfidence;
    }

    public MatchResult getColorMatch() {
        return colorMatch;
    }

    public InspectionLevel getProposedLevel() {
        return proposedLevel;
    }

    public InspectionLevel getMaxLevel() {
        return maxLevel;
    }

    public List<String> getReviewReasons() {
        return reviewReasons;
    }

    public InspectionLevel getFinalLevel() {
        return finalLevel;
    }

    public String getReviewer() {
        return reviewer;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getDecisionNotes() {
        return decisionNotes;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
