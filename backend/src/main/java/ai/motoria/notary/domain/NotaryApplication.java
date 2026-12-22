package ai.motoria.notary.domain;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.persistence.AuditableEntity;
import ai.motoria.notary.exception.NotaryErrorCodes;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Allied notary application (add-inscripcion-notarios): one per user. Everything is declared by the notary and verified
 * by hand by an ADMIN, per certification, with who and when (design D3). {@link #isAssignable(LocalDate)} is the rule the
 * appointment and sale changes use to offer a notary (design D6).
 */
@Entity
@Table(name = "notary_application", schema = "notary")
public class NotaryApplication extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NotaryStatus status;

    // Person
    @Column(name = "full_name", length = 200)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(name = "id_type", length = 20)
    private NotaryIdType idType;

    @Column(name = "id_number_enc", length = 300)
    private String idNumberEnc;

    @Column(name = "id_number_hash", length = 64)
    private String idNumberHash;

    @Column(name = "id_number_last4", length = 4)
    private String idNumberLast4;

    @Column(name = "professional_email", length = 254)
    private String professionalEmail;

    @Column(name = "professional_phone", length = 30)
    private String professionalPhone;

    // Colegio de Abogados y Abogadas de Costa Rica
    @Column(name = "bar_card_number", length = 10)
    private String barCardNumber;

    @Column(name = "bar_admission_date")
    private LocalDate barAdmissionDate;

    @Column(name = "bar_standing_declared", nullable = false)
    private boolean barStandingDeclared;

    @Column(name = "bar_standing_certificate_date")
    private LocalDate barStandingCertificateDate;

    @Column(name = "bar_standing_valid_until")
    private LocalDate barStandingValidUntil;

    // Direccion Nacional de Notariado
    @Column(name = "dnn_notary_code", length = 20)
    private String dnnNotaryCode;

    @Column(name = "dnn_enabled_since")
    private LocalDate dnnEnabledSince;

    @Column(name = "dnn_certificate_expires_on")
    private LocalDate dnnCertificateExpiresOn;

    @Column(name = "dnn_no_suspension_declared", nullable = false)
    private boolean dnnNoSuspensionDeclared;

    // BCCR digital signature
    @Column(name = "digital_signature", nullable = false)
    private boolean digitalSignature;

    @Column(name = "digital_signature_expires_on")
    private LocalDate digitalSignatureExpiresOn;

    // Office
    @Column(name = "office_name", length = 150)
    private String officeName;

    @Enumerated(EnumType.STRING)
    @Column(name = "office_province", length = 20)
    private Province officeProvince;

    @Column(name = "office_canton", length = 80)
    private String officeCanton;

    @Column(name = "office_district", length = 80)
    private String officeDistrict;

    @Column(name = "office_address", length = 500)
    private String officeAddress;

    @Column(name = "office_phone", length = 30)
    private String officePhone;

    /** Slots as "MONDAY 08:00 17:00" ({@link OfficeHours#toStored()}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "office_hours", nullable = false, columnDefinition = "jsonb")
    private List<String> officeHours = new ArrayList<>();

    /** Codes of {@link ServiceModality}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "service_modalities", nullable = false, columnDefinition = "jsonb")
    private List<String> serviceModalities = new ArrayList<>();

    @Column(name = "offers_digital_deed", nullable = false)
    private boolean offersDigitalDeed;

    /** Codes of {@link Province}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "coverage_provinces", nullable = false, columnDefinition = "jsonb")
    private List<String> coverageProvinces = new ArrayList<>();

    // Professional civil liability policy
    @Column(name = "policy_insurer", length = 120)
    private String policyInsurer;

    @Column(name = "policy_number", length = 60)
    private String policyNumber;

    @Column(name = "policy_amount", precision = 15, scale = 2)
    private BigDecimal policyAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "policy_currency", length = 3)
    private PolicyCurrency policyCurrency;

    @Column(name = "policy_valid_from")
    private LocalDate policyValidFrom;

    @Column(name = "policy_valid_until")
    private LocalDate policyValidUntil;

    // Consents
    @Column(name = "data_consent_version", length = 20)
    private String dataConsentVersion;

    @Column(name = "data_consent_at")
    private Instant dataConsentAt;

    @Column(name = "terms_version", length = 20)
    private String termsVersion;

    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    // Last withdrawal of each consent (design D13)
    @Column(name = "data_consent_revoked_at")
    private Instant dataConsentRevokedAt;

    @Column(name = "data_consent_revoked_version", length = 20)
    private String dataConsentRevokedVersion;

    @Column(name = "data_consent_revoked_by", length = 255)
    private String dataConsentRevokedBy;

    @Column(name = "terms_revoked_at")
    private Instant termsRevokedAt;

    @Column(name = "terms_revoked_version", length = 20)
    private String termsRevokedVersion;

    @Column(name = "terms_revoked_by", length = 255)
    private String termsRevokedBy;

    // Manual verification per certification
    @Column(name = "bar_verified_by", length = 255)
    private String barVerifiedBy;

    @Column(name = "bar_verified_at")
    private Instant barVerifiedAt;

    @Column(name = "dnn_verified_by", length = 255)
    private String dnnVerifiedBy;

    @Column(name = "dnn_verified_at")
    private Instant dnnVerifiedAt;

    @Column(name = "signature_verified_by", length = 255)
    private String signatureVerifiedBy;

    @Column(name = "signature_verified_at")
    private Instant signatureVerifiedAt;

    @Column(name = "policy_verified_by", length = 255)
    private String policyVerifiedBy;

    @Column(name = "policy_verified_at")
    private Instant policyVerifiedAt;

    // Expiries
    @Column(name = "earliest_expiry_on")
    private LocalDate earliestExpiryOn;

    @Column(name = "lapsed_at")
    private Instant lapsedAt;

    // Review
    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "decision_reason", length = 1000)
    private String decisionReason;

    @Column(name = "activated_at")
    private Instant activatedAt;

    protected NotaryApplication() {
    }

    public static NotaryApplication start(UUID userId, String countryCode) {
        NotaryApplication application = new NotaryApplication();
        application.id = UUID.randomUUID();
        application.userId = Objects.requireNonNull(userId);
        application.countryCode = Objects.requireNonNull(countryCode);
        application.status = NotaryStatus.DRAFT;
        return application;
    }

    // ---------- Applicant ----------

    /**
     * Replaces the declared data. A section that changes loses the verification of its certification, so the ADMIN
     * checks it again (design D3). After the first approval the name, the identity document, the bar card and the DNN
     * code are locked (design D2).
     *
     * @param idNumber the new identity number, or null to keep the current one
     */
    public void applyDetails(NotaryDetails details, ProtectedIdNumber idNumber) {
        Objects.requireNonNull(details);
        ensureEditable();
        if (status.isApproved() && changesIdentity(details, idNumber)) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_IDENTITY_LOCKED,
                    "The name, identity document, bar card and DNN code cannot change after the approval");
        }
        if (!currentBar().equals(details.bar())) {
            clearVerification(NotaryCredential.BAR_STANDING);
        }
        if (!currentDnn().equals(details.dnn())) {
            clearVerification(NotaryCredential.DNN_HABILITATION);
        }
        if (!currentSignature().equals(details.signature())) {
            clearVerification(NotaryCredential.DIGITAL_SIGNATURE);
        }
        if (!currentPolicy().equals(details.policy())) {
            clearVerification(NotaryCredential.LIABILITY_POLICY);
        }

        NotaryDetails.Person person = details.person();
        this.fullName = person.fullName();
        this.idType = person.idType();
        this.professionalEmail = person.professionalEmail();
        this.professionalPhone = person.professionalPhone();
        if (idNumber != null) {
            this.idNumberEnc = idNumber.encrypted();
            this.idNumberHash = idNumber.hash();
            this.idNumberLast4 = idNumber.last4();
        }

        NotaryDetails.Bar bar = details.bar();
        this.barCardNumber = bar.cardNumber();
        this.barAdmissionDate = bar.admissionDate();
        this.barStandingDeclared = bar.standingDeclared();
        this.barStandingCertificateDate = bar.standingCertificateDate();
        this.barStandingValidUntil = bar.standingValidUntil();

        NotaryDetails.Dnn dnn = details.dnn();
        this.dnnNotaryCode = dnn.notaryCode();
        this.dnnEnabledSince = dnn.enabledSince();
        this.dnnCertificateExpiresOn = dnn.certificateExpiresOn();
        this.dnnNoSuspensionDeclared = dnn.noSuspensionDeclared();

        NotaryDetails.Signature signature = details.signature();
        this.digitalSignature = signature.hasDigitalSignature();
        this.digitalSignatureExpiresOn = signature.hasDigitalSignature() ? signature.expiresOn() : null;

        NotaryDetails.Office office = details.office();
        this.officeName = office.name();
        this.officeProvince = office.province();
        this.officeCanton = office.canton();
        this.officeDistrict = office.district();
        this.officeAddress = office.address();
        this.officePhone = office.phone();
        this.officeHours = new ArrayList<>(office.hours().stream().map(OfficeHours::toStored).toList());
        this.serviceModalities = new ArrayList<>(office.modalities().stream().map(Enum::name).toList());
        this.offersDigitalDeed = office.offersDigitalDeed() && signature.hasDigitalSignature();
        this.coverageProvinces = new ArrayList<>(office.coverage().stream().map(Enum::name).toList());

        NotaryDetails.Policy policy = details.policy();
        this.policyInsurer = policy.insurer();
        this.policyNumber = policy.number();
        this.policyAmount = policy.amount();
        this.policyCurrency = policy.currency();
        this.policyValidFrom = policy.validFrom();
        this.policyValidUntil = policy.validUntil();

        recomputeEarliestExpiry();
    }

    /** First row of the history: (none) to DRAFT, recorded on the first save (design D2). */
    public NotaryStatusChange creationChange(Instant now) {
        return NotaryStatusChange.of(id, null, NotaryStatus.DRAFT, null, Objects.requireNonNull(now));
    }

    /**
     * Records the consents with the version of the text in force. false withdraws a consent that was given, and the
     * withdrawal is recorded (design D13).
     *
     * @param actor user id of whoever records the change (the applicant)
     */
    public void recordConsents(boolean dataConsent, String dataVersion, boolean termsAccepted, String currentTermsVersion,
                               String actor, Instant now) {
        ensureEditable();
        if (dataConsent) {
            if (!Objects.equals(dataConsentVersion, dataVersion)) {
                this.dataConsentVersion = Objects.requireNonNull(dataVersion);
                this.dataConsentAt = Objects.requireNonNull(now);
            }
        } else {
            withdrawConsent(NotaryConsent.DATA_PROCESSING, actor, now);
        }
        if (termsAccepted) {
            if (!Objects.equals(termsVersion, currentTermsVersion)) {
                this.termsVersion = Objects.requireNonNull(currentTermsVersion);
                this.termsAcceptedAt = Objects.requireNonNull(now);
            }
        } else {
            withdrawConsent(NotaryConsent.TERMS, actor, now);
        }
    }

    /**
     * Withdraws a consent in any status (Ley 8968: the holder can always revoke it). Keeps when, which version and who.
     * Without both consents the notary is not assignable and cannot be approved.
     *
     * @return true when a consent in force was withdrawn
     */
    public boolean withdrawConsent(NotaryConsent consent, String actor, Instant now) {
        if (consent == NotaryConsent.DATA_PROCESSING) {
            if (dataConsentVersion == null) {
                return false;
            }
            this.dataConsentRevokedAt = Objects.requireNonNull(now);
            this.dataConsentRevokedVersion = dataConsentVersion;
            this.dataConsentRevokedBy = Objects.requireNonNull(actor);
            this.dataConsentVersion = null;
            this.dataConsentAt = null;
            return true;
        }
        if (termsVersion == null) {
            return false;
        }
        this.termsRevokedAt = Objects.requireNonNull(now);
        this.termsRevokedVersion = termsVersion;
        this.termsRevokedBy = Objects.requireNonNull(actor);
        this.termsVersion = null;
        this.termsAcceptedAt = null;
        return true;
    }

    public boolean hasCurrentConsents(String currentDataVersion, String currentTermsVersion) {
        return currentDataVersion != null && currentDataVersion.equals(dataConsentVersion)
                && currentTermsVersion != null && currentTermsVersion.equals(termsVersion);
    }

    /** Both consents given (any version): required to be assignable and to be approved or reinstated. */
    public boolean hasConsents() {
        return dataConsentVersion != null && termsVersion != null;
    }

    /**
     * A document was attached or replaced: the certification it supports must be verified again.
     */
    public void documentReplaced(NotaryDocumentType type) {
        ensureEditable();
        if (type.credential() != null) {
            clearVerification(type.credential());
        }
    }

    public NotaryStatusChange submit(Instant now) {
        if (!status.canBeSubmitted()) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_INVALID_STATE,
                    "The application cannot be submitted in its current state");
        }
        NotaryStatus from = status;
        this.status = NotaryStatus.PENDING;
        this.submittedAt = Objects.requireNonNull(now);
        this.decisionReason = null;
        return NotaryStatusChange.of(id, from, status, null, now);
    }

    // ---------- ADMIN ----------

    public void verifyCredential(NotaryCredential credential, boolean verified, String reviewer, Instant now) {
        if (!status.isReviewable()) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_INVALID_STATE,
                    "Credentials can only be verified while the application is reviewed or approved");
        }
        if (!requiredCredentials().contains(credential)) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_CREDENTIAL_NOT_APPLICABLE,
                    "This credential does not apply to the application");
        }
        if (verified) {
            setVerification(credential, Objects.requireNonNull(reviewer), Objects.requireNonNull(now));
        } else {
            clearVerification(credential);
        }
    }

    /**
     * What is still missing to approve or reinstate: unverified credentials, documents not accepted and lapsed
     * credentials. Each group starts with its code followed by the credential or document names.
     */
    public List<String> approvalProblems(LocalDate today, Map<NotaryDocumentType, NotaryDocument> documents) {
        List<String> problems = new ArrayList<>();
        List<String> unverified = requiredCredentials().stream()
                .filter(credential -> !isVerified(credential))
                .map(Enum::name)
                .toList();
        if (!unverified.isEmpty()) {
            problems.add(NotaryErrorCodes.NOTARY_CREDENTIAL_UNVERIFIED);
            problems.addAll(unverified);
        }
        List<String> notAccepted = new ArrayList<>();
        for (NotaryDocumentType type : NotaryDocumentType.values()) {
            NotaryDocument document = documents.get(type);
            if (document == null || !document.isAccepted()) {
                notAccepted.add(type.name());
            }
        }
        if (!notAccepted.isEmpty()) {
            problems.add(NotaryErrorCodes.NOTARY_DOCUMENT_NOT_ACCEPTED);
            problems.addAll(notAccepted);
        }
        List<String> lapsed = lapsedCredentials(today).stream().map(Enum::name).toList();
        if (!lapsed.isEmpty()) {
            problems.add(NotaryErrorCodes.NOTARY_CREDENTIAL_LAPSED);
            problems.addAll(lapsed);
        }
        if (!hasConsents()) {
            problems.add(NotaryErrorCodes.NOTARY_CONSENT_WITHDRAWN);
        }
        return problems;
    }

    public NotaryStatusChange approve(String reviewer, Instant now, LocalDate today,
                                      Map<NotaryDocumentType, NotaryDocument> documents) {
        ensureStatus(NotaryStatus.PENDING);
        ensureComplete(today, documents);
        NotaryStatus from = status;
        this.status = NotaryStatus.ACTIVE;
        markReviewed(reviewer, now, null);
        if (activatedAt == null) {
            this.activatedAt = now;
        }
        this.lapsedAt = null;
        return NotaryStatusChange.of(id, from, status, null, now);
    }

    public NotaryStatusChange reject(String reviewer, String reason, Instant now) {
        ensureStatus(NotaryStatus.PENDING);
        return decide(NotaryStatus.REJECTED, reviewer, requireReason(reason), now);
    }

    public NotaryStatusChange requestChanges(String reviewer, String comment, Instant now) {
        ensureStatus(NotaryStatus.PENDING);
        return decide(NotaryStatus.CHANGES_REQUESTED, reviewer, requireReason(comment), now);
    }

    public NotaryStatusChange suspend(String reviewer, String reason, Instant now) {
        ensureStatus(NotaryStatus.ACTIVE);
        return decide(NotaryStatus.SUSPENDED, reviewer, requireReason(reason), now);
    }

    /**
     * Back to ACTIVE, with the same completeness rules as the approval (a lapsed credential must be renewed first).
     */
    public NotaryStatusChange reinstate(String reviewer, String reason, Instant now, LocalDate today,
                                        Map<NotaryDocumentType, NotaryDocument> documents) {
        ensureStatus(NotaryStatus.SUSPENDED);
        ensureComplete(today, documents);
        String trimmed = reason == null || reason.isBlank() ? null : reason.trim();
        NotaryStatusChange change = decide(NotaryStatus.ACTIVE, reviewer, trimmed, now);
        this.lapsedAt = null;
        return change;
    }

    // ---------- Expiries and assignment ----------

    /** BAR_STANDING, DNN_HABILITATION and LIABILITY_POLICY always; DIGITAL_SIGNATURE only when declared. */
    public Set<NotaryCredential> requiredCredentials() {
        Set<NotaryCredential> required = EnumSet.of(
                NotaryCredential.BAR_STANDING, NotaryCredential.DNN_HABILITATION, NotaryCredential.LIABILITY_POLICY);
        if (digitalSignature) {
            required.add(NotaryCredential.DIGITAL_SIGNATURE);
        }
        return required;
    }

    /**
     * @return the declared end of the certification, or null when it was not declared
     */
    public LocalDate expiryOf(NotaryCredential credential) {
        return switch (credential) {
            case BAR_STANDING -> barStandingValidUntil;
            case DNN_HABILITATION -> dnnCertificateExpiresOn;
            case DIGITAL_SIGNATURE -> digitalSignature ? digitalSignatureExpiresOn : null;
            case LIABILITY_POLICY -> policyValidUntil;
        };
    }

    /**
     * Required credentials that are not in force on the date: no end date declared, end date before the date, or a
     * policy whose coverage has not started yet.
     */
    public List<NotaryCredential> lapsedCredentials(LocalDate date) {
        List<NotaryCredential> lapsed = new ArrayList<>();
        for (NotaryCredential credential : requiredCredentials()) {
            LocalDate expiry = expiryOf(credential);
            boolean notInForce = expiry == null || expiry.isBefore(date);
            if (credential == NotaryCredential.LIABILITY_POLICY && policyValidFrom != null && policyValidFrom.isAfter(date)) {
                notInForce = true;
            }
            if (notInForce) {
                lapsed.add(credential);
            }
        }
        return lapsed;
    }

    /**
     * Alert for the backoffice: only declared dates count, so a draft without dates shows no alert.
     */
    public ExpiryAlert expiryAlert(LocalDate date, int warningDays) {
        LocalDate warningLimit = date.plusDays(Math.max(warningDays, 0));
        boolean expiring = false;
        for (NotaryCredential credential : requiredCredentials()) {
            LocalDate expiry = expiryOf(credential);
            if (expiry == null) {
                continue;
            }
            if (expiry.isBefore(date)) {
                return ExpiryAlert.EXPIRED;
            }
            if (!expiry.isAfter(warningLimit)) {
                expiring = true;
            }
        }
        return expiring ? ExpiryAlert.EXPIRING_SOON : ExpiryAlert.NONE;
    }

    /**
     * The notary can be offered for an appointment or a sale on the date (design D6): ACTIVE, every required credential
     * verified by an ADMIN, every one in force on that date and both consents given (design D13). A suspended, lapsed,
     * unverified notary or one who withdrew a consent is not.
     */
    public boolean isAssignable(LocalDate date) {
        Objects.requireNonNull(date);
        if (status != NotaryStatus.ACTIVE || !hasConsents()) {
            return false;
        }
        for (NotaryCredential credential : requiredCredentials()) {
            if (!isVerified(credential)) {
                return false;
            }
        }
        return lapsedCredentials(date).isEmpty();
    }

    /**
     * May work the files assigned to them: approved (ACTIVE, not suspended) and with every credential in force. A
     * notary who is not keeps their files frozen until an ADMIN reinstates them or the backoffice reassigns them.
     */
    public boolean inGoodStanding(LocalDate date) {
        return status == NotaryStatus.ACTIVE && lapsedCredentials(Objects.requireNonNull(date)).isEmpty();
    }

    /**
     * Keeps the lapse marker in line with the dates (daily job and every change).
     *
     * @return true when an ACTIVE notary has just lapsed (the caller publishes notary.credentials.lapsed once)
     */
    public boolean refreshLapse(LocalDate today, Instant now) {
        boolean lapsed = status == NotaryStatus.ACTIVE && !lapsedCredentials(today).isEmpty();
        if (!lapsed) {
            this.lapsedAt = null;
            return false;
        }
        if (lapsedAt == null) {
            this.lapsedAt = Objects.requireNonNull(now);
            return true;
        }
        return false;
    }

    public boolean isVerified(NotaryCredential credential) {
        return verifiedAt(credential) != null;
    }

    public String verifiedBy(NotaryCredential credential) {
        return switch (credential) {
            case BAR_STANDING -> barVerifiedBy;
            case DNN_HABILITATION -> dnnVerifiedBy;
            case DIGITAL_SIGNATURE -> signatureVerifiedBy;
            case LIABILITY_POLICY -> policyVerifiedBy;
        };
    }

    public Instant verifiedAt(NotaryCredential credential) {
        return switch (credential) {
            case BAR_STANDING -> barVerifiedAt;
            case DNN_HABILITATION -> dnnVerifiedAt;
            case DIGITAL_SIGNATURE -> signatureVerifiedAt;
            case LIABILITY_POLICY -> policyVerifiedAt;
        };
    }

    // ---------- Current sections (equality with the incoming details and responses) ----------

    public NotaryDetails.Person currentPerson() {
        return new NotaryDetails.Person(fullName, idType, professionalEmail, professionalPhone);
    }

    public NotaryDetails.Bar currentBar() {
        return new NotaryDetails.Bar(barCardNumber, barAdmissionDate, barStandingDeclared, barStandingCertificateDate,
                barStandingValidUntil);
    }

    public NotaryDetails.Dnn currentDnn() {
        return new NotaryDetails.Dnn(dnnNotaryCode, dnnEnabledSince, dnnCertificateExpiresOn, dnnNoSuspensionDeclared);
    }

    public NotaryDetails.Signature currentSignature() {
        return new NotaryDetails.Signature(digitalSignature, digitalSignature ? digitalSignatureExpiresOn : null);
    }

    public NotaryDetails.Office currentOffice() {
        List<OfficeHours> hours = officeHours == null ? List.of() : officeHours.stream()
                .map(OfficeHours::fromStored)
                .flatMap(Optional::stream)
                .toList();
        return new NotaryDetails.Office(officeName, officeProvince, officeCanton, officeDistrict, officeAddress,
                officePhone, hours, modalities(), offersDigitalDeed, coverage());
    }

    public NotaryDetails.Policy currentPolicy() {
        return new NotaryDetails.Policy(policyInsurer, policyNumber, policyAmount, policyCurrency, policyValidFrom,
                policyValidUntil);
    }

    // ---------- Internals ----------

    private boolean changesIdentity(NotaryDetails details, ProtectedIdNumber idNumber) {
        return !Objects.equals(fullName, details.person().fullName())
                || idType != details.person().idType()
                || (idNumber != null && !idNumber.hash().equals(idNumberHash))
                || !Objects.equals(barCardNumber, details.bar().cardNumber())
                || !Objects.equals(dnnNotaryCode, details.dnn().notaryCode());
    }

    private void ensureEditable() {
        if (!status.isEditableByApplicant()) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_NOT_EDITABLE,
                    "The application is being reviewed and cannot be changed");
        }
    }

    private void ensureStatus(NotaryStatus expected) {
        if (status != expected) {
            throw new InvalidStateException(NotaryErrorCodes.NOTARY_INVALID_STATE,
                    "The application must be " + expected + " but is " + status);
        }
    }

    private void ensureComplete(LocalDate today, Map<NotaryDocumentType, NotaryDocument> documents) {
        List<String> problems = approvalProblems(today, documents);
        if (!problems.isEmpty()) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_APPROVAL_INCOMPLETE,
                    "Every credential must be verified and in force and every document accepted", problems);
        }
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException(NotaryErrorCodes.NOTARY_REASON_REQUIRED, "A reason is required");
        }
        return reason.trim();
    }

    private NotaryStatusChange decide(NotaryStatus target, String reviewer, String reason, Instant now) {
        NotaryStatus from = status;
        this.status = target;
        markReviewed(reviewer, now, reason);
        return NotaryStatusChange.of(id, from, target, reason, now);
    }

    private void markReviewed(String reviewer, Instant now, String reason) {
        this.reviewedBy = Objects.requireNonNull(reviewer);
        this.reviewedAt = Objects.requireNonNull(now);
        this.decisionReason = reason;
    }

    private void setVerification(NotaryCredential credential, String reviewer, Instant now) {
        switch (credential) {
            case BAR_STANDING -> {
                barVerifiedBy = reviewer;
                barVerifiedAt = now;
            }
            case DNN_HABILITATION -> {
                dnnVerifiedBy = reviewer;
                dnnVerifiedAt = now;
            }
            case DIGITAL_SIGNATURE -> {
                signatureVerifiedBy = reviewer;
                signatureVerifiedAt = now;
            }
            case LIABILITY_POLICY -> {
                policyVerifiedBy = reviewer;
                policyVerifiedAt = now;
            }
        }
    }

    private void clearVerification(NotaryCredential credential) {
        switch (credential) {
            case BAR_STANDING -> {
                barVerifiedBy = null;
                barVerifiedAt = null;
            }
            case DNN_HABILITATION -> {
                dnnVerifiedBy = null;
                dnnVerifiedAt = null;
            }
            case DIGITAL_SIGNATURE -> {
                signatureVerifiedBy = null;
                signatureVerifiedAt = null;
            }
            case LIABILITY_POLICY -> {
                policyVerifiedBy = null;
                policyVerifiedAt = null;
            }
        }
    }

    private void recomputeEarliestExpiry() {
        LocalDate earliest = null;
        for (NotaryCredential credential : requiredCredentials()) {
            LocalDate expiry = expiryOf(credential);
            if (expiry != null && (earliest == null || expiry.isBefore(earliest))) {
                earliest = expiry;
            }
        }
        this.earliestExpiryOn = earliest;
    }

    private List<ServiceModality> modalities() {
        List<ServiceModality> values = new ArrayList<>();
        if (serviceModalities != null) {
            for (ServiceModality modality : ServiceModality.values()) {
                if (serviceModalities.contains(modality.name())) {
                    values.add(modality);
                }
            }
        }
        return values;
    }

    private List<Province> coverage() {
        List<Province> values = new ArrayList<>();
        if (coverageProvinces != null) {
            for (Province province : Province.values()) {
                if (coverageProvinces.contains(province.name())) {
                    values.add(province);
                }
            }
        }
        return values;
    }

    // ---------- Getters ----------

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getCountryCode() {
        return countryCode;
    }

    public NotaryStatus getStatus() {
        return status;
    }

    public String getFullName() {
        return fullName;
    }

    public NotaryIdType getIdType() {
        return idType;
    }

    public String getIdNumberEnc() {
        return idNumberEnc;
    }

    public String getIdNumberHash() {
        return idNumberHash;
    }

    public String getIdNumberLast4() {
        return idNumberLast4;
    }

    public String getProfessionalEmail() {
        return professionalEmail;
    }

    public String getProfessionalPhone() {
        return professionalPhone;
    }

    public String getBarCardNumber() {
        return barCardNumber;
    }

    public String getDnnNotaryCode() {
        return dnnNotaryCode;
    }

    public boolean hasDigitalSignature() {
        return digitalSignature;
    }

    public String getOfficeName() {
        return officeName;
    }

    public Province getOfficeProvince() {
        return officeProvince;
    }

    public BigDecimal getPolicyAmount() {
        return policyAmount;
    }

    public String getDataConsentVersion() {
        return dataConsentVersion;
    }

    public Instant getDataConsentAt() {
        return dataConsentAt;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public Instant getDataConsentRevokedAt() {
        return dataConsentRevokedAt;
    }

    public String getDataConsentRevokedVersion() {
        return dataConsentRevokedVersion;
    }

    public String getDataConsentRevokedBy() {
        return dataConsentRevokedBy;
    }

    public Instant getTermsRevokedAt() {
        return termsRevokedAt;
    }

    public String getTermsRevokedVersion() {
        return termsRevokedVersion;
    }

    public String getTermsRevokedBy() {
        return termsRevokedBy;
    }

    public LocalDate getEarliestExpiryOn() {
        return earliestExpiryOn;
    }

    public Instant getLapsedAt() {
        return lapsedAt;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }
}
