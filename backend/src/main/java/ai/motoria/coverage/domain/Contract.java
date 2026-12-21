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
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * An issued policy or an active warranty (design D3): the only thing that allows showing «Asegurado» or «Con garantía
 * activa». It always has a number, a start date and a claims channel given by the partner.
 */
@Entity
@Table(name = "contract", schema = "coverage")
public class Contract extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "product", nullable = false, length = 20, updatable = false)
    private CoverageProduct product;

    @Column(name = "request_id", updatable = false)
    private UUID requestId;

    @Column(name = "included_warranty_id", updatable = false)
    private UUID includedWarrantyId;

    @Column(name = "holder_id", nullable = false, updatable = false)
    private UUID holderId;

    @Column(name = "partner_id")
    private UUID partnerId;

    @Column(name = "number", nullable = false, length = 60)
    private String number;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "claims_channel", nullable = false, length = 200)
    private String claimsChannel;

    @Column(name = "plan_months")
    private Integer planMonths;

    @Column(name = "covered_components", length = 200)
    private String coveredComponents;

    @Column(name = "premium", precision = 12, scale = 2)
    private BigDecimal premium;

    @Column(name = "max_claim_amount", precision = 12, scale = 2)
    private BigDecimal maxClaimAmount;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "waiting_days", nullable = false)
    private int waitingDays;

    @Column(name = "waiting_km", nullable = false)
    private int waitingKm;

    @Column(name = "start_km")
    private Integer startKm;

    @Column(name = "max_km")
    private Integer maxKm;

    @Column(name = "recorded_failures", length = 500)
    private String recordedFailures;

    @Column(name = "listing_id")
    private UUID listingId;

    @Column(name = "vehicle_label", length = 200)
    private String vehicleLabel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ContractStatus status;

    @Column(name = "upgrade_offered", nullable = false)
    private boolean upgradeOffered;

    /** The document the partner issued (policy or warranty certificate). */
    @Column(name = "document_url", length = 500)
    private String documentUrl;

    /** When the operator checked the dates against that document. */
    @Column(name = "dates_verified_at")
    private Instant datesVerifiedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Contract() {
    }

    /** Terms of the plan; null components means all of them. */
    public record Terms(Integer planMonths, Set<ClaimComponent> components, BigDecimal premium,
                        BigDecimal maxClaimAmount, String currency, int waitingDays, int waitingKm, Integer startKm,
                        Integer maxKm) {
    }

    public static Contract issue(CoverageProduct product, UUID requestId, UUID includedWarrantyId, UUID holderId,
                                 UUID partnerId, String number, Instant startsAt, Instant endsAt, String claimsChannel,
                                 Terms terms) {
        if (product == CoverageProduct.FINANCING) {
            throw new IllegalArgumentException("Financing has no policy");
        }
        if (number == null || number.isBlank() || claimsChannel == null || claimsChannel.isBlank()
                || startsAt == null) {
            throw new IllegalStateException("A policy or warranty needs its number, start date and claims channel");
        }
        if (endsAt == null || !endsAt.isAfter(startsAt)) {
            throw new IllegalStateException("The coverage must end after it starts");
        }
        if (requestId == null && includedWarrantyId == null) {
            throw new IllegalArgumentException("A contract comes from a request or an included warranty");
        }
        Contract contract = new Contract();
        contract.id = UUID.randomUUID();
        contract.product = product;
        contract.requestId = requestId;
        contract.includedWarrantyId = includedWarrantyId;
        contract.holderId = Objects.requireNonNull(holderId);
        contract.partnerId = partnerId;
        contract.number = number.strip();
        contract.startsAt = startsAt;
        contract.endsAt = endsAt;
        contract.claimsChannel = claimsChannel.strip();
        contract.status = ContractStatus.ACTIVE;
        if (terms != null) {
            contract.planMonths = terms.planMonths();
            contract.coveredComponents = terms.components() == null || terms.components().isEmpty() ? null
                    : terms.components().stream().map(Enum::name).sorted().collect(Collectors.joining(","));
            contract.premium = terms.premium();
            contract.maxClaimAmount = terms.maxClaimAmount();
            contract.currency = terms.currency();
            contract.waitingDays = Math.max(0, terms.waitingDays());
            contract.waitingKm = Math.max(0, terms.waitingKm());
            contract.startKm = terms.startKm();
            contract.maxKm = terms.maxKm();
        }
        return contract;
    }

    public void describeVehicle(UUID listingId, String label, String recordedFailures) {
        this.listingId = listingId;
        this.vehicleLabel = label == null || label.isBlank() ? null : label.strip();
        this.recordedFailures = recordedFailures == null || recordedFailures.isBlank() ? null : recordedFailures;
    }

    /**
     * The issued document and the moment its dates were checked against it. A policy is shown as in force only with
     * both (design D13): number, verified dates and document.
     */
    public void document(String url, Instant verifiedAt) {
        String clean = url == null || url.isBlank() ? null : url.strip();
        if (clean != null && !clean.matches("(?i)^https?://\\S+$")) {
            throw new IllegalArgumentException("The document must be an http or https address");
        }
        this.documentUrl = clean;
        this.datesVerifiedAt = verifiedAt;
    }

    /** Number, start and claims channel always exist; a policy also needs its document and verified dates. */
    public boolean evidenced() {
        return product != CoverageProduct.INSURANCE || (documentUrl != null && datesVerifiedAt != null);
    }

    /** Shown as «vigente» / «activa»: within its dates and with the evidence its product needs. */
    public boolean inForceAt(Instant now) {
        return coversAt(now) && evidenced();
    }

    public void offerUpgrade() {
        this.upgradeOffered = true;
    }

    public void cancel() {
        this.status = ContractStatus.CANCELLED;
    }

    /** Active and within its dates: the warranty a claim can be reported on. */
    public boolean coversAt(Instant now) {
        return status == ContractStatus.ACTIVE && !now.isBefore(startsAt) && now.isBefore(endsAt);
    }

    public Set<ClaimComponent> components() {
        if (coveredComponents == null) {
            return EnumSet.allOf(ClaimComponent.class);
        }
        return Arrays.stream(coveredComponents.split(",")).map(ClaimComponent::parse)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(ClaimComponent.class)));
    }

    /**
     * Automatic coverage check of a report (design D4): waiting period (days and km), component covered and km limit.
     * Returns the codes that failed; an empty list means the report is within the plan. The case is opened anyway and
     * a person reviews it.
     */
    public List<String> check(ClaimComponent component, int mileage, Instant now) {
        List<String> warnings = new java.util.ArrayList<>();
        if (waitingDays > 0 && now.isBefore(startsAt.plus(Duration.ofDays(waitingDays)))) {
            warnings.add("WAITING_PERIOD_DAYS");
        }
        if (waitingKm > 0 && startKm != null && mileage < startKm + waitingKm) {
            warnings.add("WAITING_PERIOD_KM");
        }
        if (!components().contains(component)) {
            warnings.add("COMPONENT_NOT_COVERED");
        }
        if (maxKm != null && mileage > maxKm) {
            warnings.add("MILEAGE_LIMIT");
        }
        return warnings;
    }

    public boolean belongsTo(UUID userId) {
        return holderId.equals(userId);
    }

    public UUID getId() {
        return id;
    }

    public CoverageProduct getProduct() {
        return product;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public UUID getIncludedWarrantyId() {
        return includedWarrantyId;
    }

    public UUID getHolderId() {
        return holderId;
    }

    public UUID getPartnerId() {
        return partnerId;
    }

    public String getNumber() {
        return number;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public String getClaimsChannel() {
        return claimsChannel;
    }

    public Integer getPlanMonths() {
        return planMonths;
    }

    public String getCoveredComponents() {
        return coveredComponents;
    }

    public BigDecimal getPremium() {
        return premium;
    }

    public BigDecimal getMaxClaimAmount() {
        return maxClaimAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public int getWaitingDays() {
        return waitingDays;
    }

    public int getWaitingKm() {
        return waitingKm;
    }

    public Integer getStartKm() {
        return startKm;
    }

    public Integer getMaxKm() {
        return maxKm;
    }

    public String getRecordedFailures() {
        return recordedFailures;
    }

    public UUID getListingId() {
        return listingId;
    }

    public String getVehicleLabel() {
        return vehicleLabel;
    }

    public ContractStatus getStatus() {
        return status;
    }

    public String getDocumentUrl() {
        return documentUrl;
    }

    public Instant getDatesVerifiedAt() {
        return datesVerifiedAt;
    }

    public boolean isUpgradeOffered() {
        return upgradeOffered;
    }
}
