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
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

    @Column(name = "listing_id", updatable = false)
    private UUID listingId;

    @Column(name = "vehicle_id", updatable = false)
    private UUID vehicleId;

    @Column(name = "appointment_id", updatable = false)
    private UUID appointmentId;

    @Column(name = "seller_id")
    private UUID sellerId;

    @Column(name = "buyer_id")
    private UUID buyerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "requested_by_party", length = 10)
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

    // add-modulo-notarios: the notarial file (expediente) of the transfer ------------------------------------------

    @Column(name = "case_number", length = 20)
    private String caseNumber;

    @Column(name = "agreed_price", precision = 18, scale = 2)
    private BigDecimal agreedPrice;

    @Column(name = "fiscal_value", precision = 18, scale = 2)
    private BigDecimal fiscalValue;

    @Column(name = "fee_override", precision = 15, scale = 2)
    private BigDecimal feeOverride;

    @Column(name = "fee_override_reason", length = MAX_REASON_LENGTH)
    private String feeOverrideReason;

    @Column(name = "fees_paid_at")
    private Instant feesPaidAt;

    @Column(name = "fees_paid_via", length = 10)
    private String feesPaidVia;

    @Column(name = "fees_offline_reference", length = 120)
    private String feesOfflineReference;

    @Column(name = "invoice_number", length = 60)
    private String invoiceNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "signing_mode", nullable = false, length = 15)
    private SigningMode signingMode = SigningMode.IN_PERSON;

    @Column(name = "signing_place", length = 300)
    private String signingPlace;

    @Column(name = "deed_number", length = 30)
    private String deedNumber;

    @Column(name = "deed_protocol_ref", length = 120)
    private String deedProtocolRef;

    @Column(name = "deed_signed_on")
    private LocalDate deedSignedOn;

    @Column(name = "registry_presentation_number", length = 40)
    private String registryPresentationNumber;

    @Column(name = "registry_presented_on")
    private LocalDate registryPresentedOn;

    @Column(name = "registry_defects", length = 2000)
    private String registryDefects;

    @Column(name = "registry_defect_noted_on")
    private LocalDate registryDefectNotedOn;

    @Column(name = "registry_registered_on")
    private LocalDate registryRegisteredOn;

    @Column(name = "retention_until")
    private LocalDate retentionUntil;

    @Column(name = "review_version")
    private Integer reviewVersion;

    @Column(name = "review_sent_at")
    private Instant reviewSentAt;

    /**
     * Fees agreed outside the configured range of the tariff wait for the backoffice: PENDING until it approves them
     * (APPROVED); null when the fees are within the range or follow the tariff.
     */
    @Column(name = "fee_review_status", length = 10)
    private String feeReviewStatus;

    @Column(name = "fee_review_note", length = MAX_REASON_LENGTH)
    private String feeReviewNote;

    @Column(name = "fee_reviewed_by", length = 255)
    private String feeReviewedBy;

    @Column(name = "fee_reviewed_at")
    private Instant feeReviewedAt;

    // add-tramite-notarial-externo: a file the notary opens for a vehicle that was not sold through Motoria ----------

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", nullable = false, updatable = false, length = 10)
    private TransferOrigin origin = TransferOrigin.LISTING;

    @Column(name = "external_plate", updatable = false, length = 12)
    private String externalPlate;

    @Column(name = "external_brand", length = 80)
    private String externalBrand;

    @Column(name = "external_model", length = 80)
    private String externalModel;

    @Column(name = "external_year")
    private Integer externalYear;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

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

    /**
     * add-tramite-notarial-externo: the notary opens the file of a vehicle that has no listing in Motoria. There is no
     * listing, appointment nor vehicle of Motoria's registry: the vehicle is what the notary declares, not verified by
     * Motoria. The notary is assigned from the start and the parties are linked later, each with their own account
     * ({@link #linkParty}); until both are, the file cannot go to the parties' review.
     */
    public static TransferRequest external(ExternalVehicle vehicle, String countryCode, BigDecimal declaredPrice,
                                           String currency, TransferCostPayer payer, UUID notaryApplicationId,
                                           UUID notaryUserId, Instant now) {
        Objects.requireNonNull(vehicle);
        if (declaredPrice == null || declaredPrice.signum() <= 0) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_TERMS_INVALID, "Amounts must be positive");
        }
        TransferRequest transfer = new TransferRequest();
        transfer.id = UUID.randomUUID();
        transfer.origin = TransferOrigin.EXTERNAL;
        transfer.countryCode = Objects.requireNonNull(countryCode);
        transfer.externalPlate = Objects.requireNonNull(vehicle.plate());
        transfer.externalBrand = Objects.requireNonNull(vehicle.brand());
        transfer.externalModel = Objects.requireNonNull(vehicle.model());
        transfer.externalYear = vehicle.year();
        transfer.listingPrice = declaredPrice;
        transfer.listingCurrency = Objects.requireNonNull(currency);
        transfer.costPayer = Objects.requireNonNull(payer);
        transfer.notaryApplicationId = Objects.requireNonNull(notaryApplicationId);
        transfer.notaryUserId = Objects.requireNonNull(notaryUserId);
        String actor = notaryUserId.toString();
        transfer.assignedAt = now;
        transfer.assignedBy = actor;
        transfer.status = TransferStatus.NOTARY_ASSIGNED;
        transfer.statusChangedAt = Objects.requireNonNull(now);
        transfer.statusChangedBy = actor;
        return transfer;
    }

    /** The vehicle as the notary declares it; Motoria has not verified it. */
    public record ExternalVehicle(String plate, String brand, String model, int year) {
    }

    /**
     * A party of an external file enters with their own account (the service has checked the invitation and that the
     * account is not the notary's). One account cannot be both parties, and a party is linked once.
     */
    public void linkParty(TransferParty party, UUID userId) {
        Objects.requireNonNull(userId);
        if (origin != TransferOrigin.EXTERNAL || status == TransferStatus.CANCELLED) {
            throw invalidTransition(status);
        }
        UUID current = party == TransferParty.SELLER ? sellerId : buyerId;
        UUID other = party == TransferParty.SELLER ? buyerId : sellerId;
        if (current != null || userId.equals(other) || userId.equals(notaryUserId)) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVITE_NOT_USABLE,
                    "This account cannot take this place in the file");
        }
        if (party == TransferParty.SELLER) {
            this.sellerId = userId;
        } else {
            this.buyerId = userId;
        }
    }

    public boolean isExternal() {
        return origin == TransferOrigin.EXTERNAL;
    }

    /** Both parties have an account in the file (always true for a transfer born from a listing). */
    public boolean partiesLinked() {
        return sellerId != null && buyerId != null;
    }

    public UUID partyUserId(TransferParty party) {
        return party == TransferParty.SELLER ? sellerId : buyerId;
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
        if (origin == TransferOrigin.EXTERNAL) {
            // The parties chose this notary outside Motoria: Motoria cannot put another one in their place.
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_EXTERNAL_NOT_REASSIGNABLE,
                    "A file opened by its notary cannot be reassigned");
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
     * The assigned notary moves the transfer with the generic moves of add-citas-y-compraventa (today only «documents
     * pending»). Scheduling, signing and the Registry go through the steps of the file ({@link #scheduleSigning},
     * {@link #markSigned}, {@link #presentToRegistry}, {@link #markRegistered}), which require the accepted draft and
     * the paid expenses: the generic move cannot skip them.
     *
     * @param scheduled      ignored (kept for the request format)
     * @param consentVersion ignored (kept for the request format)
     */
    public void advance(TransferStatus target, Instant scheduled, String note, String consentVersion, String actor,
                        Instant now) {
        if (!status.notaryCanMoveTo(target)) {
            throw invalidTransition(target);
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

    // add-modulo-notarios ---------------------------------------------------------------------------------------------

    /** Number shown to people (TR-2026-0142); given once by the service from a database sequence. */
    public void numberCase(String number) {
        if (this.caseNumber == null && number != null) {
            this.caseNumber = number;
        }
    }

    /**
     * Terms the notary confirms for the deed and the expenses: agreed price, fiscal value, who pays and an optional
     * adjustment of the fees (the tariff is a reference, Decreto 43704-JP-MEIC), always with a reason the parties see.
     * Locked once the expenses are paid.
     */
    public boolean updateTerms(BigDecimal price, BigDecimal fiscal, TransferCostPayer payer, BigDecimal override,
                               String overrideReason) {
        requireOpenFile();
        if (feesPaidAt != null) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_ALREADY_PAID,
                    "The expenses are paid; the terms can no longer change");
        }
        if (price != null && price.signum() <= 0 || fiscal != null && fiscal.signum() < 0
                || override != null && override.signum() < 0) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_TERMS_INVALID, "Amounts must be positive");
        }
        String reason = clean(overrideReason, MAX_REASON_LENGTH);
        if (override != null && reason == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REASON_REQUIRED,
                    "Adjusting the fees needs a reason the parties will see");
        }
        BigDecimal newPrice = price != null ? price : agreedPrice;
        TransferCostPayer newPayer = payer != null ? payer : costPayer;
        boolean changed = !sameAmount(newPrice, agreedPrice) || !sameAmount(fiscal, fiscalValue)
                || newPayer != costPayer || !sameAmount(override, feeOverride);
        this.agreedPrice = newPrice;
        this.fiscalValue = fiscal;
        this.costPayer = newPayer;
        this.feeOverride = override;
        this.feeOverrideReason = override == null ? null : reason;
        return changed;
    }

    private static boolean sameAmount(BigDecimal first, BigDecimal second) {
        return first == null ? second == null : second != null && first.compareTo(second) == 0;
    }

    /**
     * The terms (amounts or who pays) changed after the parties accepted: the file goes back to their review, they must
     * accept again. Only before the expenses are paid (the service refuses changes with a charge open or paid).
     */
    public void backToReview(String actor, Instant now) {
        if (status == TransferStatus.FEES_PENDING && feesPaidAt == null) {
            changeStatus(TransferStatus.PARTIES_REVIEW, actor, now);
        }
    }

    /** Fees outside the configured range of the tariff: they wait for the backoffice. Within the range: cleared. */
    public void feesNeedReview(boolean needed) {
        if (needed) {
            this.feeReviewStatus = "PENDING";
            this.feeReviewNote = null;
            this.feeReviewedBy = null;
            this.feeReviewedAt = null;
        } else {
            this.feeReviewStatus = null;
        }
    }

    /**
     * The backoffice approves the fees outside the range, or rejects them: the fees go back to the tariff (the
     * service invalidates the acceptances, as with any change of the fees).
     */
    public void reviewFees(boolean approve, String note, String by, Instant now) {
        if (!"PENDING".equals(feeReviewStatus)) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_INVALID_TRANSITION,
                    "The fees are not waiting for a review");
        }
        String cleaned = clean(note, MAX_REASON_LENGTH);
        if (!approve && cleaned == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REASON_REQUIRED,
                    "Rejecting the fees needs a reason");
        }
        this.feeReviewStatus = approve ? "APPROVED" : null;
        this.feeReviewNote = cleaned;
        this.feeReviewedBy = by;
        this.feeReviewedAt = now;
        if (!approve) {
            this.feeOverride = null;
            this.feeOverrideReason = null;
        }
    }

    public boolean feesAwaitReview() {
        return "PENDING".equals(feeReviewStatus);
    }

    /** Price on which the deed and the expenses are computed: the agreed one, else the listing price. */
    public BigDecimal priceForDeed() {
        return agreedPrice != null ? agreedPrice : listingPrice;
    }

    /** The first version of the draft moves an assigned file to DRAFTING. */
    public void startDrafting(String actor, Instant now) {
        if (!TransferStatus.DRAFT_EDITABLE.contains(status)) {
            throw invalidTransition(TransferStatus.DRAFTING);
        }
        if (feesPaidAt != null) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_ALREADY_PAID,
                    "The expenses are paid; the draft is locked");
        }
        if (status == TransferStatus.NOTARY_ASSIGNED || status == TransferStatus.DOCUMENTS_PENDING) {
            changeStatus(TransferStatus.DRAFTING, actor, now);
        }
    }

    /** Sends a version to the parties: the acceptances of any earlier version stop counting (the service records it). */
    public void sendForReview(int version, String actor, Instant now) {
        if (!partiesLinked()) {
            throw new InvalidStateException(TransferErrorCodes.CASE_PARTIES_NOT_LINKED,
                    "Both parties must enter the file with their account before the draft is sent");
        }
        startDrafting(actor, now);
        this.reviewVersion = version;
        this.reviewSentAt = now;
        changeStatus(TransferStatus.PARTIES_REVIEW, actor, now);
    }

    /** Both parties accepted the version under review. */
    public void partiesAccepted(String actor, Instant now) {
        if (status != TransferStatus.PARTIES_REVIEW) {
            throw invalidTransition(TransferStatus.FEES_PENDING);
        }
        changeStatus(TransferStatus.FEES_PENDING, actor, now);
    }

    /**
     * The expenses were paid online (payment module) or the notary records they were paid outside Motoria.
     *
     * @param via ONLINE or OFFLINE
     */
    public void feesSettled(String via, String reference, Instant now) {
        if (status != TransferStatus.FEES_PENDING) {
            throw invalidTransition(TransferStatus.FEES_PENDING);
        }
        if (feesPaidAt == null) {
            this.feesPaidAt = now;
            this.feesPaidVia = via;
            this.feesOfflineReference = clean(reference, 120);
        }
    }

    /** Electronic invoice of the notary (the notary issues it; Motoria only keeps its number). */
    public void recordInvoice(String number) {
        this.invoiceNumber = clean(number, 60);
    }

    /**
     * In-person signing at the notary's office (the default way). Needs the expenses paid, a future date and both
     * consents in force (the notary needs both parties' data).
     */
    public void scheduleSigning(Instant at, String place, String consentVersion, String actor, Instant now) {
        boolean firstTime = status == TransferStatus.FEES_PENDING && feesPaidAt != null;
        if (!firstTime && status != TransferStatus.SCHEDULED) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_FEES_PENDING,
                    "The signing can be scheduled once both parties accepted and the expenses are paid");
        }
        if (at == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_SCHEDULE_REQUIRED, "The date is required");
        }
        if (!at.isAfter(now)) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_SCHEDULE_IN_PAST,
                    "The signing date must be in the future");
        }
        if (!hasConsent(TransferParty.BUYER, consentVersion) || !hasConsent(TransferParty.SELLER, consentVersion)) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_CONSENT_PENDING,
                    "Both parties must consent to share their data with the notary");
        }
        this.scheduledAt = at;
        this.signingPlace = clean(place, 300);
        this.signingMode = SigningMode.IN_PERSON;
        changeStatus(TransferStatus.SCHEDULED, actor, now);
    }

    /** The notary records the signed deed: number, reference of the protocol (tomo/folio) and date. */
    public void markSigned(String number, String protocolRef, LocalDate signedOn, String actor, Instant now) {
        if (status != TransferStatus.SCHEDULED) {
            throw invalidTransition(TransferStatus.SIGNED);
        }
        String cleanedNumber = clean(number, 30);
        if (cleanedNumber == null || signedOn == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_DEED_DATA_REQUIRED,
                    "The deed number and the date are required");
        }
        this.deedNumber = cleanedNumber;
        this.deedProtocolRef = clean(protocolRef, 120);
        this.deedSignedOn = signedOn;
        changeStatus(TransferStatus.SIGNED, actor, now);
    }

    /** Presentation (or new presentation after correcting defects) of the testimony to the Registro Nacional. */
    public void presentToRegistry(String presentationNumber, LocalDate presentedOn, String actor, Instant now) {
        if (status != TransferStatus.SIGNED && status != TransferStatus.DEFECTIVE) {
            throw invalidTransition(TransferStatus.PRESENTED);
        }
        String number = clean(presentationNumber, 40);
        if (number == null || presentedOn == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REGISTRY_DATA_REQUIRED,
                    "The presentation number and date are required");
        }
        if (deedNumber == null) {
            throw new InvalidStateException(TransferErrorCodes.TRANSFER_DEED_DATA_REQUIRED,
                    "Record the signed deed first");
        }
        this.registryPresentationNumber = number;
        this.registryPresentedOn = presentedOn;
        changeStatus(TransferStatus.PRESENTED, actor, now);
    }

    public void markDefective(String defects, LocalDate notedOn, String actor, Instant now) {
        if (status != TransferStatus.PRESENTED) {
            throw invalidTransition(TransferStatus.DEFECTIVE);
        }
        String cleaned = clean(defects, 2000);
        if (cleaned == null || notedOn == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REGISTRY_DATA_REQUIRED,
                    "The defects and the date are required");
        }
        this.registryDefects = cleaned;
        this.registryDefectNotedOn = notedOn;
        changeStatus(TransferStatus.DEFECTIVE, actor, now);
    }

    /** Registered: from now the retention period of the file starts (Ley 8968). */
    public void markRegistered(LocalDate registeredOn, int retentionYears, String actor, Instant now) {
        if (status != TransferStatus.PRESENTED) {
            throw invalidTransition(TransferStatus.REGISTERED);
        }
        if (registeredOn == null) {
            throw new InvalidRequestException(TransferErrorCodes.TRANSFER_REGISTRY_DATA_REQUIRED,
                    "The registration date is required");
        }
        this.registryRegisteredOn = registeredOn;
        this.retentionUntil = registeredOn.plusYears(Math.max(retentionYears, 1));
        changeStatus(TransferStatus.REGISTERED, actor, now);
    }

    /** The stage of the file shown in the eight steps of the portal. */
    public CaseStage stage() {
        return CaseStage.of(status, feesPaidAt != null);
    }

    private void requireOpenFile() {
        if (!TransferStatus.BEFORE_SIGNATURE.contains(status) || status == TransferStatus.REQUESTED) {
            throw invalidTransition(status);
        }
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

    public TransferOrigin getOrigin() {
        return origin;
    }

    public String getExternalPlate() {
        return externalPlate;
    }

    public String getExternalBrand() {
        return externalBrand;
    }

    public String getExternalModel() {
        return externalModel;
    }

    public Integer getExternalYear() {
        return externalYear;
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

    public String getCaseNumber() {
        return caseNumber;
    }

    public BigDecimal getAgreedPrice() {
        return agreedPrice;
    }

    public BigDecimal getFiscalValue() {
        return fiscalValue;
    }

    public BigDecimal getFeeOverride() {
        return feeOverride;
    }

    public String getFeeOverrideReason() {
        return feeOverrideReason;
    }

    public Instant getFeesPaidAt() {
        return feesPaidAt;
    }

    public String getFeesPaidVia() {
        return feesPaidVia;
    }

    public String getFeesOfflineReference() {
        return feesOfflineReference;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public SigningMode getSigningMode() {
        return signingMode;
    }

    public String getSigningPlace() {
        return signingPlace;
    }

    public String getDeedNumber() {
        return deedNumber;
    }

    public String getDeedProtocolRef() {
        return deedProtocolRef;
    }

    public LocalDate getDeedSignedOn() {
        return deedSignedOn;
    }

    public String getRegistryPresentationNumber() {
        return registryPresentationNumber;
    }

    public LocalDate getRegistryPresentedOn() {
        return registryPresentedOn;
    }

    public String getRegistryDefects() {
        return registryDefects;
    }

    public LocalDate getRegistryDefectNotedOn() {
        return registryDefectNotedOn;
    }

    public LocalDate getRegistryRegisteredOn() {
        return registryRegisteredOn;
    }

    public LocalDate getRetentionUntil() {
        return retentionUntil;
    }

    public Integer getReviewVersion() {
        return reviewVersion;
    }

    public Instant getReviewSentAt() {
        return reviewSentAt;
    }

    public String getFeeReviewStatus() {
        return feeReviewStatus;
    }

    public String getFeeReviewNote() {
        return feeReviewNote;
    }

    public String getFeeReviewedBy() {
        return feeReviewedBy;
    }

    public Instant getFeeReviewedAt() {
        return feeReviewedAt;
    }

    public String getAssignedBy() {
        return assignedBy;
    }
}
