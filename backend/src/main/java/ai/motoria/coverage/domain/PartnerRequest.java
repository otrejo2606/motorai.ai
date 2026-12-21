package ai.motoria.coverage.domain;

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
 * A buyer's request of insurance, warranty or financing to a partner (add-respaldo-aliados, design D2 and D3). Its
 * status follows the strict machine of its product ({@link ProductFlow}); an invalid move throws
 * {@link IllegalStateException}. ISSUED and ACTIVE are reached only through {@link #markCovered} once the contract
 * (policy number, start date and claims channel) exists, so nothing shows «Asegurado» without a policy.
 */
@Entity
@Table(name = "partner_request", schema = "coverage")
public class PartnerRequest extends AuditableEntity {

    public static final int MAX_NOTE = 1000;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "code", nullable = false, length = 9, updatable = false)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "product", nullable = false, length = 20, updatable = false)
    private CoverageProduct product;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 25)
    private RequestStatus status;

    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;

    @Column(name = "partner_id", nullable = false, updatable = false)
    private UUID partnerId;

    @Column(name = "agreement_id", updatable = false)
    private UUID agreementId;

    @Column(name = "vehicle_key", nullable = false, length = 120, updatable = false)
    private String vehicleKey;

    @Column(name = "listing_id", updatable = false)
    private UUID listingId;

    @Column(name = "external_url", length = 500, updatable = false)
    private String externalUrl;

    @Column(name = "verification_order_id", updatable = false)
    private UUID verificationOrderId;

    @Column(name = "credit_application_id", updatable = false)
    private UUID creditApplicationId;

    @Column(name = "vehicle_plate", length = 12)
    private String vehiclePlate;

    @Column(name = "vehicle_vin_partial", length = 8)
    private String vehicleVinPartial;

    @Column(name = "vehicle_brand", length = 80)
    private String vehicleBrand;

    @Column(name = "vehicle_model", length = 80)
    private String vehicleModel;

    @Column(name = "vehicle_year")
    private Integer vehicleYear;

    @Column(name = "vehicle_mileage")
    private Integer vehicleMileage;

    @Column(name = "vehicle_captured_at", nullable = false)
    private Instant vehicleCapturedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "contact_type", length = 30)
    private RuleEvent contactType;

    @Column(name = "consent_version", nullable = false, length = 20, updatable = false)
    private String consentVersion;

    @Column(name = "consented_at", nullable = false, updatable = false)
    private Instant consentedAt;

    @Column(name = "recorded_failures", length = 500)
    private String recordedFailures;

    @Column(name = "partner_decision_note", length = MAX_NOTE)
    private String partnerDecisionNote;

    /**
     * Evidence that a policy is not the insurance a bank already included in the buyer's loan (add-estudio-crediticio
     * D14): without it, such a policy is not attributed to Motoria.
     */
    @Column(name = "loan_insurance_evidence", length = 500)
    private String loanInsuranceEvidence;

    @Column(name = "status_note", length = MAX_NOTE)
    private String statusNote;

    @Column(name = "attribution_until", nullable = false)
    private Instant attributionUntil;

    @Column(name = "prior_customer", nullable = false)
    private boolean priorCustomer;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closing_amount", precision = 14, scale = 2)
    private BigDecimal closingAmount;

    @Column(name = "closing_currency", length = 3)
    private String closingCurrency;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private RequestSource source;

    @Enumerated(EnumType.STRING)
    @Column(name = "origin", length = 25, updatable = false)
    private RequestOrigin origin;

    @Column(name = "requested_plan_months")
    private Integer requestedPlanMonths;

    @Column(name = "requested_price", precision = 12, scale = 2)
    private BigDecimal requestedPrice;

    @Column(name = "requested_currency", length = 3)
    private String requestedCurrency;

    @Enumerated(EnumType.STRING)
    @Column(name = "rv_scope", length = 35)
    private RvScope rvScope;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PartnerRequest() {
    }

    /**
     * @param consentVersion version of the specific consent text the buyer accepted (product and partner); required
     * @param attributionWindow window of the agreement (30 days by default)
     */
    public static PartnerRequest create(String code, CoverageProduct product, UUID buyerId, UUID partnerId,
                                        UUID agreementId, String vehicleKey, UUID listingId, String externalUrl,
                                        UUID verificationOrderId, VehicleInfo vehicle, String consentVersion,
                                        Instant consentedAt, Duration attributionWindow, RequestSource source) {
        if (consentVersion == null || consentVersion.isBlank() || consentedAt == null) {
            throw new IllegalStateException("A request needs the buyer's specific consent");
        }
        if (vehicleKey == null || vehicleKey.isBlank()) {
            throw new IllegalArgumentException("A request needs the vehicle");
        }
        PartnerRequest request = new PartnerRequest();
        request.id = UUID.randomUUID();
        request.code = Objects.requireNonNull(code);
        request.product = Objects.requireNonNull(product);
        request.status = ProductFlow.initial(product);
        request.buyerId = Objects.requireNonNull(buyerId);
        request.partnerId = Objects.requireNonNull(partnerId);
        request.agreementId = agreementId;
        request.vehicleKey = vehicleKey;
        request.listingId = listingId;
        request.externalUrl = externalUrl;
        request.verificationOrderId = verificationOrderId;
        request.vehiclePlate = vehicle.plate();
        request.vehicleVinPartial = vehicle.vinPartial();
        request.vehicleBrand = vehicle.brand();
        request.vehicleModel = vehicle.model();
        request.vehicleYear = vehicle.year();
        request.vehicleMileage = vehicle.mileage();
        request.vehicleCapturedAt = vehicle.capturedAt() == null ? consentedAt : vehicle.capturedAt();
        request.consentVersion = consentVersion;
        request.consentedAt = consentedAt;
        request.attributionUntil = consentedAt.plus(attributionWindow);
        request.source = source == null ? RequestSource.BUYER : source;
        return request;
    }

    /** Financing mirror of a credit request of add-estudio-crediticio (not duplicated: linked by its id). */
    public void linkCreditApplication(UUID creditApplicationId) {
        if (product != CoverageProduct.FINANCING) {
            throw new IllegalStateException("Only a financing request mirrors a credit request");
        }
        this.creditApplicationId = Objects.requireNonNull(creditApplicationId);
    }

    /** Where the buyer asked from (design D13). Set once, when the request is created. */
    public void origin(RequestOrigin origin) {
        this.origin = origin;
    }

    /**
     * The optional warranty plan the buyer chose (design D12) with its starting price. It is a reference for the
     * provider's quote: the price the buyer pays is the one in the provider's offer.
     */
    public void requestPlan(int months, BigDecimal startingPrice, String currency) {
        if (product != CoverageProduct.WARRANTY) {
            throw new IllegalStateException("Only a warranty request has a plan");
        }
        if (months < 1 || months > 60) {
            throw new IllegalArgumentException("A plan lasts between 1 and 60 months");
        }
        this.requestedPlanMonths = months;
        this.requestedPrice = startingPrice;
        this.requestedCurrency = startingPrice == null ? null : currency;
    }

    /** Motorhomes: chassis and engine only, or also the living area (data for the provider). */
    public void rvScope(RvScope scope) {
        if (scope != null && product != CoverageProduct.WARRANTY) {
            throw new IllegalStateException("Only a warranty request distinguishes chassis and living area");
        }
        this.rvScope = scope;
    }

    public void contactType(RuleEvent type) {
        if (type != null && !type.isContact()) {
            throw new IllegalArgumentException("Not a contact type");
        }
        this.contactType = type;
    }

    /** Failures recorded by the inspection (for example a leak): the warranty needs a written decision before an offer. */
    public void recordFailures(String failures) {
        this.recordedFailures = failures == null || failures.isBlank() ? null : cut(failures.strip(), 500);
    }

    public void loanInsuranceEvidence(String evidence) {
        this.loanInsuranceEvidence = evidence == null || evidence.isBlank() ? null : cut(evidence.strip(), 500);
    }

    public String getLoanInsuranceEvidence() {
        return loanInsuranceEvidence;
    }

    public void partnerDecision(String note) {
        this.partnerDecisionNote = note == null || note.isBlank() ? null : cut(note.strip(), MAX_NOTE);
    }

    public void markPriorCustomer(boolean prior) {
        this.priorCustomer = prior;
    }

    /**
     * Moves along the product's own machine. ISSUED and ACTIVE need a contract ({@link #markCovered}); DISBURSED needs
     * the amount ({@link #disburse}); OFFERED with a recorded failure needs the partner's written decision.
     */
    public void move(RequestStatus to, String note, Instant now) {
        if (to == RequestStatus.ISSUED || to == RequestStatus.ACTIVE || to == RequestStatus.DISBURSED) {
            throw new IllegalStateException("Coverage needs the policy, the warranty or the disbursement data");
        }
        apply(to, note, now);
    }

    /** The partner issued the policy or activated the warranty: the contract already holds number, start and channel. */
    public void markCovered(Contract contract, Instant now) {
        if (product == CoverageProduct.FINANCING || contract == null || contract.getProduct() != product
                || !id.equals(contract.getRequestId())) {
            throw new IllegalStateException("The contract does not belong to this request");
        }
        apply(ProductFlow.coveredStatus(product), null, now);
        this.closingAmount = contract.getPremium();
        this.closingCurrency = contract.getCurrency();
    }

    public void disburse(BigDecimal amount, String currency, Instant now) {
        if (product != CoverageProduct.FINANCING || amount == null || amount.signum() <= 0) {
            throw new IllegalStateException("A disbursement needs a positive amount reported by the bank");
        }
        apply(RequestStatus.DISBURSED, null, now);
        this.closingAmount = amount;
        this.closingCurrency = currency;
    }

    private void apply(RequestStatus to, String note, Instant now) {
        if (!ProductFlow.canMove(product, status, to)) {
            throw new IllegalStateException("A " + product + " request cannot go from " + status + " to " + to);
        }
        if (product == CoverageProduct.WARRANTY && to == RequestStatus.OFFERED && recordedFailures != null
                && partnerDecisionNote == null) {
            throw new IllegalStateException("The inspection recorded a failure: the provider's written decision is required");
        }
        this.status = to;
        this.statusNote = note == null || note.isBlank() ? null : cut(note.strip(), MAX_NOTE);
        if (!to.isOpen()) {
            this.closedAt = now;
        }
    }

    public boolean belongsTo(UUID userId) {
        return buyerId.equals(userId);
    }

    public VehicleInfo vehicle() {
        return new VehicleInfo(vehiclePlate, vehicleVinPartial, vehicleBrand, vehicleModel, vehicleYear, vehicleMileage,
                vehicleCapturedAt);
    }

    private static String cut(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }

    public UUID getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public CoverageProduct getProduct() {
        return product;
    }

    public RequestStatus getStatus() {
        return status;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public UUID getAgreementId() {
        return agreementId;
    }

    public String getVehicleKey() {
        return vehicleKey;
    }

    public UUID getListingId() {
        return listingId;
    }

    public String getExternalUrl() {
        return externalUrl;
    }

    public UUID getVerificationOrderId() {
        return verificationOrderId;
    }

    public UUID getCreditApplicationId() {
        return creditApplicationId;
    }

    public RuleEvent getContactType() {
        return contactType;
    }

    public String getConsentVersion() {
        return consentVersion;
    }

    public Instant getConsentedAt() {
        return consentedAt;
    }

    public String getRecordedFailures() {
        return recordedFailures;
    }

    public String getPartnerDecisionNote() {
        return partnerDecisionNote;
    }

    public String getStatusNote() {
        return statusNote;
    }

    public Instant getAttributionUntil() {
        return attributionUntil;
    }

    public boolean isPriorCustomer() {
        return priorCustomer;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public BigDecimal getClosingAmount() {
        return closingAmount;
    }

    public String getClosingCurrency() {
        return closingCurrency;
    }

    public RequestSource getSource() {
        return source;
    }

    public RequestOrigin getOrigin() {
        return origin;
    }

    public Integer getRequestedPlanMonths() {
        return requestedPlanMonths;
    }

    public BigDecimal getRequestedPrice() {
        return requestedPrice;
    }

    public String getRequestedCurrency() {
        return requestedCurrency;
    }

    public RvScope getRvScope() {
        return rvScope;
    }
}
