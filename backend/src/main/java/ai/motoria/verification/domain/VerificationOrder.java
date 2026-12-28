package ai.motoria.verification.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A paid order to verify a vehicle seen on any platform (add-orden-verificacion, design D2). Every transition is
 * guarded here and repeated by CHECK constraints in V73; an invalid one throws {@link IllegalStateException}.
 */
@Entity
@Table(name = "verification_order", schema = "verification")
public class VerificationOrder extends AuditableEntity {

    public static final int MAX_TEXT = 2000;
    /** The registry answered but its data waits for the analyst: the order cannot be delivered yet. */
    public static final String REGISTRY_WAITING = "WAITING";

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 9, updatable = false)
    private String code;

    @Column(name = "requester_id", nullable = false, updatable = false)
    private UUID requesterId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "plate", nullable = false, length = 12)
    private String plate;

    @Column(name = "listing_url", length = 500)
    private String listingUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 10)
    private VerificationLevel level;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "contact_name", nullable = false, length = 120)
    private String contactName;

    @Column(name = "contact_phone", nullable = false, length = 30)
    private String contactPhone;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(name = "owner_consent", nullable = false)
    private boolean ownerConsent;

    @Column(name = "consent_version", nullable = false, length = 20)
    private String consentVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private VerificationStatus status;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "assigned_to", length = 255)
    private String assignedTo;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "vehicle_id")
    private UUID vehicleId;

    @Column(name = "registry_answer", length = 20)
    private String registryAnswer;

    @Column(name = "registry_checked_at")
    private Instant registryCheckedAt;

    @Column(name = "inspection_id")
    private UUID inspectionId;

    @Column(name = "ai_summary", length = MAX_TEXT)
    private String aiSummary;

    @Column(name = "mechanical_summary", length = MAX_TEXT)
    private String mechanicalSummary;

    @Column(name = "conclusion", length = MAX_TEXT)
    private String conclusion;

    @Enumerated(EnumType.STRING)
    @Column(name = "verdict", length = 20)
    private VerificationVerdict verdict;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "close_reason", length = 300)
    private String closeReason;

    @Column(name = "report_token_hash", length = 64)
    private String reportTokenHash;

    @Column(name = "report_expires_at")
    private Instant reportExpiresAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected VerificationOrder() {
    }

    public static VerificationOrder create(String code, UUID requesterId, String countryCode, String plate,
                                           String listingUrl, VerificationLevel level, BigDecimal amount,
                                           String currency, String contactName, String contactPhone,
                                           String contactEmail, boolean ownerConsent, String consentVersion) {
        if (level == VerificationLevel.FULL && !ownerConsent) {
            throw new IllegalStateException("The in-person review needs the owner's consent");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("An order needs a positive price");
        }
        VerificationOrder order = new VerificationOrder();
        order.id = UUID.randomUUID();
        order.code = Objects.requireNonNull(code);
        order.requesterId = Objects.requireNonNull(requesterId);
        order.countryCode = Objects.requireNonNull(countryCode);
        order.plate = Objects.requireNonNull(plate);
        order.listingUrl = listingUrl;
        order.level = Objects.requireNonNull(level);
        order.amount = amount;
        order.currency = Objects.requireNonNull(currency);
        order.contactName = Objects.requireNonNull(contactName);
        order.contactPhone = Objects.requireNonNull(contactPhone);
        order.contactEmail = contactEmail;
        order.ownerConsent = ownerConsent;
        order.consentVersion = Objects.requireNonNull(consentVersion);
        order.status = VerificationStatus.PENDING_PAYMENT;
        return order;
    }

    public void attachCharge(UUID chargeId) {
        ensure(status == VerificationStatus.PENDING_PAYMENT && this.chargeId == null, "attach a charge");
        this.chargeId = Objects.requireNonNull(chargeId);
    }

    /**
     * The charge of this order was paid.
     *
     * @return false when the order no longer waits for that payment (cancelled meanwhile): the charge is refunded
     */
    public boolean markPaid(UUID paidCharge, Instant now) {
        if (status != VerificationStatus.PENDING_PAYMENT || paidCharge == null || !paidCharge.equals(chargeId)) {
            return false;
        }
        status = VerificationStatus.PAID;
        paidAt = now;
        return true;
    }

    /** The charge expired or failed: the order closes without service. */
    public void cancelUnpaid(UUID unpaidCharge, Instant now) {
        if (status == VerificationStatus.PENDING_PAYMENT && unpaidCharge != null && unpaidCharge.equals(chargeId)) {
            close(VerificationStatus.CANCELLED, "Pago no completado", now);
        }
    }

    /** The requester gives up before paying; a payment that still arrives is refunded. */
    public void cancelByRequester(Instant now) {
        ensure(status == VerificationStatus.PENDING_PAYMENT, "cancel");
        close(VerificationStatus.CANCELLED, "Cancelada por la persona solicitante", now);
    }

    public void start(String operator, Instant now) {
        ensure(status == VerificationStatus.PAID, "start");
        status = VerificationStatus.IN_PROGRESS;
        assignedTo = operator;
    }

    public void assignPartner(UUID partnerId) {
        ensure(level.needsMechanicalReview(), "assign a partner to a BASIC order");
        ensure(VerificationStatus.OPEN_PAID.contains(status), "assign a partner");
        this.partnerId = Objects.requireNonNull(partnerId);
    }

    /** FULL only: the partner is assigned and the order waits for the owner to bring the vehicle. */
    public void waitForOwner() {
        ensure(level.needsMechanicalReview(), "wait for the owner of a BASIC order");
        ensure(status == VerificationStatus.IN_PROGRESS && partnerId != null, "wait for the owner");
        status = VerificationStatus.WAITING_OWNER;
    }

    public void ownerReady() {
        ensure(status == VerificationStatus.WAITING_OWNER, "resume");
        status = VerificationStatus.IN_PROGRESS;
    }

    public void recordRegistry(UUID vehicleId, String answer, Instant now) {
        ensureWorking("record the registry check");
        this.vehicleId = Objects.requireNonNull(vehicleId);
        this.registryAnswer = Objects.requireNonNull(answer);
        this.registryCheckedAt = now;
    }

    public void linkInspection(UUID inspectionId) {
        ensureWorking("link an inspection");
        this.inspectionId = inspectionId;
    }

    public void saveResults(String aiSummary, String mechanicalSummary, String conclusion, VerificationVerdict verdict) {
        ensureWorking("save the results");
        this.aiSummary = clean(aiSummary);
        this.mechanicalSummary = level.needsMechanicalReview() ? clean(mechanicalSummary) : null;
        this.conclusion = clean(conclusion);
        this.verdict = verdict;
    }

    /** What is still missing to deliver, null when the order can be delivered. */
    public String missingForDelivery() {
        if (status != VerificationStatus.IN_PROGRESS) {
            return "STATUS";
        }
        if (registryAnswer == null || REGISTRY_WAITING.equals(registryAnswer)) {
            return "REGISTRY";
        }
        if (aiSummary == null) {
            return "AI_SUMMARY";
        }
        if (level.needsMechanicalReview() && (partnerId == null || mechanicalSummary == null)) {
            return "MECHANICAL_REVIEW";
        }
        if (conclusion == null || verdict == null) {
            return "CONCLUSION";
        }
        return null;
    }

    public void deliver(Instant now) {
        ensure(missingForDelivery() == null, "deliver (missing " + missingForDelivery() + ")");
        status = VerificationStatus.DELIVERED;
        deliveredAt = now;
        closedAt = now;
    }

    /**
     * A new share link of the delivered report; it replaces the previous one.
     *
     * @return the token, shown once to the requester (only its hash is stored)
     */
    public String issueShareToken(Instant now, Duration validity) {
        ensure(status == VerificationStatus.DELIVERED, "share the report");
        String token = ReportTokens.newToken();
        reportTokenHash = ReportTokens.hash(token);
        reportExpiresAt = now.plus(validity);
        return token;
    }

    public void revokeShareToken() {
        reportTokenHash = null;
        reportExpiresAt = null;
    }

    public boolean sharedReportReadable(Instant now) {
        return status == VerificationStatus.DELIVERED && reportTokenHash != null && reportExpiresAt != null
                && reportExpiresAt.isAfter(now);
    }

    /** The service cannot be delivered: the payment is given back (the payment module retries until accepted). */
    public void refund(String reason, Instant now) {
        ensure(VerificationStatus.OPEN_PAID.contains(status), "refund");
        close(VerificationStatus.REFUNDED, reason, now);
    }

    public boolean belongsTo(UUID userId) {
        return requesterId.equals(userId);
    }

    private void ensureWorking(String action) {
        ensure(status == VerificationStatus.IN_PROGRESS || status == VerificationStatus.WAITING_OWNER, action);
    }

    private void close(VerificationStatus closed, String reason, Instant now) {
        status = closed;
        closedAt = now;
        String value = reason == null || reason.isBlank() ? "-" : reason.strip();
        closeReason = value.length() > 300 ? value.substring(0, 300) : value;
    }

    private static String clean(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        return value.length() > MAX_TEXT ? value.substring(0, MAX_TEXT) : value;
    }

    private void ensure(boolean condition, String action) {
        if (!condition) {
            throw new IllegalStateException("Cannot " + action + " an order in status " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public UUID getRequesterId() {
        return requesterId;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public String getPlate() {
        return plate;
    }

    public String getListingUrl() {
        return listingUrl;
    }

    public VerificationLevel getLevel() {
        return level;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getContactName() {
        return contactName;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public boolean isOwnerConsent() {
        return ownerConsent;
    }

    public String getConsentVersion() {
        return consentVersion;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public String getAssignedTo() {
        return assignedTo;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public String getRegistryAnswer() {
        return registryAnswer;
    }

    public Instant getRegistryCheckedAt() {
        return registryCheckedAt;
    }

    public UUID getInspectionId() {
        return inspectionId;
    }

    public String getAiSummary() {
        return aiSummary;
    }

    public String getMechanicalSummary() {
        return mechanicalSummary;
    }

    public String getConclusion() {
        return conclusion;
    }

    public VerificationVerdict getVerdict() {
        return verdict;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getCloseReason() {
        return closeReason;
    }

    public String getReportTokenHash() {
        return reportTokenHash;
    }

    public Instant getReportExpiresAt() {
        return reportExpiresAt;
    }
}
