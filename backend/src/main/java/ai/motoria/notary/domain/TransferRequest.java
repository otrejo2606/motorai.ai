package ai.motoria.notary.domain;

import ai.motoria.common.domain.TransferCostPayer;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.notary.exception.TransferErrorCodes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Request to transfer a vehicle through an allied notary after a completed visit (add-citas-y-compraventa, design D7).
 * Who pays the notary's fees is copied from the listing when the request is made (design D9). Each party may consent,
 * separately and expressly, to share their contact data with the assigned notary (design D8, Ley 8968); the version of
 * the text and the date are stored, the consent may be revoked, and it is in force only for the current text.
 */
@Entity
@Table(name = "transfer_request", schema = "notary")
public class TransferRequest extends AuditableEntity {

    static final int MAX_REASON_LENGTH = 500;
    static final int MAX_NOTE_LENGTH = 1000;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "vehicle_id", nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(name = "appointment_id", nullable = false, updatable = false)
    private UUID appointmentId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_by_party", nullable = false, length = 10)
    private TransferParty requestedByParty;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TransferStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "cost_payer", nullable = false, length = 10)
    private TransferCostPayer costPayer;

    @Column(name = "listing_price", precision = 18, scale = 2)
    private BigDecimal listingPrice;

    @Column(name = "listing_currency", length = 3)
    private String listingCurrency;

    @Column(name = "notary_application_id")
    private UUID notaryApplicationId;

    @Column(name = "notary_user_id")
    private UUID notaryUserId;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    @Column(name = "assigned_by", length = 255)
    private String assignedBy;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "status_note", length = MAX_NOTE_LENGTH)
    private String statusNote;

    @Column(name = "cancellation_reason", length = MAX_REASON_LENGTH)
    private String cancellationReason;

    @Column(name = "buyer_consent_version", length = 20)
    private String buyerConsentVersion;

    @Column(name = "buyer_consent_at")
    private Instant buyerConsentAt;

    @Column(name = "buyer_consent_revoked_at")
    private Instant buyerConsentRevokedAt;

    @Column(name = "seller_consent_version", length = 20)
    private String sellerConsentVersion;

    @Column(name = "seller_consent_at")
    private Instant sellerConsentAt;

    @Column(name = "seller_consent_revoked_at")
    private Instant sellerConsentRevokedAt;

    @Column(name = "status_changed_at", nullable = false)
    private Instant statusChangedAt;

    @Column(name = "status_changed_by", nullable = false, length = 255)
    private String statusChangedBy;

    protected TransferRequest() {
    }

    /** The parties, listing and vehicle come from a completed appointment; the service has checked it. */
    public static TransferRequest request(Sale sale, TransferParty requestedBy, String actor, Instant now) {
        TransferRequest transfer = new TransferRequest();
        transfer.id = UUID.randomUUID();
        transfer.countryCode = Objects.requireNonNull(sale.countryCode());
        transfer.listingId = Objects.requireNonNull(sale.listingId());
        transfer.vehicleId = Objects.requireNonNull(sale.vehicleId());
        transfer.appointmentId = Objects.requireNonNull(sale.appointmentId());
        transfer.sellerId = Objects.requireNonNull(sale.sellerId());
        transfer.buyerId = Objects.requireNonNull(sale.buyerId());
        transfer.costPayer = Objects.requireNonNull(sale.costPayer());
        transfer.listingPrice = sale.price();
        transfer.listingCurrency = sale.currency();
        transfer.requestedByParty = Objects.requireNonNull(requestedBy);
        transfer.status = TransferStatus.REQUESTED;
        transfer.statusChangedAt = Objects.requireNonNull(now);
        transfer.statusChangedBy = Objects.requireNonNull(actor);
        return transfer;
    }

    /** What the request copies from the listing and the appointment. */
    public record Sale(String countryCode, UUID listingId, UUID vehicleId, UUID appointmentId, UUID sellerId,
                       UUID buyerId, TransferCostPayer costPayer, BigDecimal price, String currency) {
    }

    /**
     * The backoffice assigns a notary, or another one before SIGNED; the service has checked that the notary is
     * assignable (habilitation and policy in force). Reassigning clears the date the former notary set.
     */
    public void assignNotary(UUID applicationId, UUID notaryUser, String actor, Instant now) {
        if (!status.isAssignable()) {
            throw invalidTransition(TransferStatus.NOTARY_ASSIGNED);
        }
        this.notaryApplicationId = Objects.requireNonNull(applicationId);
        this.notaryUserId = Objects.requireNonNull(notaryUser);
        this.assignedAt = now;
        this.assignedBy = actor;
        this.scheduledAt = null;
        this.statusNote = null;
        changeStatus(TransferStatus.NOTARY_ASSIGNED, actor, now);
    }

    /**
     * The assigned notary moves the transfer forward.
     * <ul>
     *     <li>SCHEDULED needs a future date and both consents in force for the current text version (the notary
     *     needs both parties' data).</li>
     *     <li>The note is free text of the notary for the parties (documents to bring, for instance).</li>
     * </ul>
     *
     * @param consentVersion version of the consent text in force
     */
    public void advance(TransferStatus target, Instant scheduled, String note, String consentVersion, String actor,
                        Instant now) {
        if (!status.notaryCanMoveTo(target)) {
            throw invalidTransition(target);
        }
        if (target == TransferStatus.SCHEDULED) {
            if (scheduled == null) {
                throw new InvalidRequestException(TransferErrorCodes.TRANSFER_SCHEDULE_REQUIRED,
                        "The signing date is required");
            }
            if (!scheduled.isAfter(now)) {
                throw new InvalidRequestException(TransferErrorCodes.TRANSFER_SCHEDULE_IN_PAST,
                        "The signing date must be in the future");
            }
            if (!hasConsent(TransferParty.BUYER, consentVersion) || !hasConsent(TransferParty.SELLER, consentVersion)) {
                throw new InvalidStateException(TransferErrorCodes.TRANSFER_CONSENT_PENDING,
                        "Both parties must consent to share their data with the notary");
            }
            this.scheduledAt = scheduled;
        }
        this.statusNote = clean(note, MAX_NOTE_LENGTH);
        changeStatus(target, actor, now);
    }

    /**
     * @param reason required when Motoria cancels ({@code reasonRequired}), optional for the parties
     */
    public void cancel(String reason, boolean reasonRequired, String actor, Instant now) {
        String cleaned = clean(reason, MAX_REASON_LENGTH);
        if (reasonRequired && cleaned == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REASON_REQUIRED,
                    "The reason of the cancellation is required");
        }
        if (!status.isCancellable()) {
            throw invalidTransition(TransferStatus.CANCELLED);
        }
        this.cancellationReason = cleaned;
        changeStatus(TransferStatus.CANCELLED, actor, now);
    }

    /** Separate, express consent of one party to share their contact with the assigned notary. */
    public void grantConsent(TransferParty party, String version, Instant now) {
        Objects.requireNonNull(version);
        if (party == TransferParty.BUYER) {
            this.buyerConsentVersion = version;
            this.buyerConsentAt = now;
            this.buyerConsentRevokedAt = null;
        } else {
            this.sellerConsentVersion = version;
            this.sellerConsentAt = now;
            this.sellerConsentRevokedAt = null;
        }
    }

    /** Revoking does not delete the record of the consent; the notary stops seeing the data from now on. */
    public void revokeConsent(TransferParty party, Instant now) {
        if (party == TransferParty.BUYER && buyerConsentAt != null && buyerConsentRevokedAt == null) {
            this.buyerConsentRevokedAt = now;
        } else if (party == TransferParty.SELLER && sellerConsentAt != null && sellerConsentRevokedAt == null) {
            this.sellerConsentRevokedAt = now;
        }
    }

    /**
     * A consent is in force when it was given, not revoked, and for the text currently shown (design D8, Ley 8968: an
     * informed consent covers only the text the person read). When the text changes, every party must consent again.
     *
     * @param currentVersion version of the consent text in force (motoria.notary.transfer-consent-version)
     */
    public boolean hasConsent(TransferParty party, String currentVersion) {
        return party == TransferParty.BUYER
                ? buyerConsentAt != null && buyerConsentRevokedAt == null
                        && Objects.equals(buyerConsentVersion, currentVersion)
                : sellerConsentAt != null && sellerConsentRevokedAt == null
                        && Objects.equals(sellerConsentVersion, currentVersion);
    }

    public TransferParty partyOf(UUID userId) {
        if (Objects.equals(userId, buyerId)) {
            return TransferParty.BUYER;
        }
        if (Objects.equals(userId, sellerId)) {
            return TransferParty.SELLER;
        }
        return null;
    }

    public boolean isAssignedTo(UUID notaryUser) {
        return notaryUser != null && notaryUser.equals(notaryUserId) && status != TransferStatus.REQUESTED;
    }

    private void changeStatus(TransferStatus target, String actor, Instant now) {
        this.status = target;
        this.statusChangedAt = Objects.requireNonNull(now);
        this.statusChangedBy = Objects.requireNonNull(actor);
    }

    private InvalidStateException invalidTransition(TransferStatus target) {
        return new InvalidStateException(TransferErrorCodes.TRANSFER_INVALID_TRANSITION,
                "A transfer in state " + status + " cannot move to " + target);
    }

    private static String clean(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    public UUID getId() {
        return id;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getVehicleId() {
        return vehicleId;
    }

    public UUID getAppointmentId() {
        return appointmentId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public TransferParty getRequestedByParty() {
        return requestedByParty;
    }

    public TransferStatus getStatus() {
        return status;
    }

    public TransferCostPayer getCostPayer() {
        return costPayer;
    }

    public BigDecimal getListingPrice() {
        return listingPrice;
    }

    public String getListingCurrency() {
        return listingCurrency;
    }

    public UUID getNotaryApplicationId() {
        return notaryApplicationId;
    }

    public UUID getNotaryUserId() {
        return notaryUserId;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public String getStatusNote() {
        return statusNote;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public String getBuyerConsentVersion() {
        return buyerConsentVersion;
    }

    public Instant getBuyerConsentAt() {
        return buyerConsentAt;
    }

    public Instant getBuyerConsentRevokedAt() {
        return buyerConsentRevokedAt;
    }

    public String getSellerConsentVersion() {
        return sellerConsentVersion;
    }

    public Instant getSellerConsentAt() {
        return sellerConsentAt;
    }

    public Instant getSellerConsentRevokedAt() {
        return sellerConsentRevokedAt;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }
}
