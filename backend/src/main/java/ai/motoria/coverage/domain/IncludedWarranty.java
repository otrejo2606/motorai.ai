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
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * «Vender con garantía» (add-respaldo-aliados, design D11): the seller pays a surcharge with the certification; Motoria
 * buys the basic coverage under a collective policy and the buyer becomes the insured on the sale date. The listing
 * shows «Se vende con garantía» only while it is ON_SALE with a current certification.
 */
@Entity
@Table(name = "included_warranty", schema = "coverage")
public class IncludedWarranty extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 25)
    private IncludedWarrantyStatus status;

    @Column(name = "surcharge", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal surcharge;

    @Column(name = "currency", nullable = false, length = 3, updatable = false)
    private String currency;

    @Column(name = "plan_months", nullable = false, updatable = false)
    private int planMonths;

    @Column(name = "terms_version", nullable = false, length = 20, updatable = false)
    private String termsVersion;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Column(name = "paid_at")
    private Instant paidAt;

    @Column(name = "certification_id")
    private UUID certificationId;

    @Column(name = "certification_valid_until")
    private Instant certificationValidUntil;

    @Column(name = "sold_at")
    private Instant soldAt;

    @Column(name = "buyer_id")
    private UUID buyerId;

    @Column(name = "contract_id")
    private UUID contractId;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "close_reason", length = 300)
    private String closeReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected IncludedWarranty() {
    }

    public static IncludedWarranty enroll(UUID listingId, UUID sellerId, BigDecimal surcharge, String currency,
                                          int planMonths, String termsVersion) {
        if (surcharge == null || surcharge.signum() <= 0) {
            throw new IllegalArgumentException("The included warranty needs a positive surcharge");
        }
        IncludedWarranty warranty = new IncludedWarranty();
        warranty.id = UUID.randomUUID();
        warranty.listingId = Objects.requireNonNull(listingId);
        warranty.sellerId = Objects.requireNonNull(sellerId);
        warranty.surcharge = surcharge;
        warranty.currency = Objects.requireNonNull(currency);
        warranty.planMonths = planMonths;
        warranty.termsVersion = Objects.requireNonNull(termsVersion);
        warranty.status = IncludedWarrantyStatus.PENDING_PAYMENT;
        return warranty;
    }

    public void attachCharge(UUID chargeId) {
        this.chargeId = chargeId;
    }

    /** @return false when it no longer waits for this payment (the payment module refunds it) */
    public boolean markPaid(UUID chargeId, Instant now) {
        if (status != IncludedWarrantyStatus.PENDING_PAYMENT || !Objects.equals(this.chargeId, chargeId)) {
            return false;
        }
        paidAt = now;
        status = IncludedWarrantyStatus.AWAITING_CERTIFICATION;
        return true;
    }

    public void cancelUnpaid(UUID chargeId, Instant now) {
        if (status == IncludedWarrantyStatus.PENDING_PAYMENT && Objects.equals(this.chargeId, chargeId)) {
            close(IncludedWarrantyStatus.CANCELLED, "Pago no completado", now);
        }
    }

    /** The certification of the listing was issued (or renewed): the listing can show «Se vende con garantía». */
    public void certified(UUID certificationId, Instant validUntil) {
        if (status != IncludedWarrantyStatus.AWAITING_CERTIFICATION && status != IncludedWarrantyStatus.ON_SALE) {
            throw new IllegalStateException("The included warranty does not wait for a certification");
        }
        this.certificationId = Objects.requireNonNull(certificationId);
        this.certificationValidUntil = Objects.requireNonNull(validUntil);
        this.status = IncludedWarrantyStatus.ON_SALE;
    }

    /** Shown on the listing: on sale and the certification still current. */
    public boolean sellsWithWarranty(Instant now) {
        return status == IncludedWarrantyStatus.ON_SALE && certificationValidUntil != null
                && certificationValidUntil.isAfter(now);
    }

    /**
     * The sale: the coverage passes to the buyer on the sale date, only if the certification was current that day.
     */
    public void activate(UUID buyerId, Instant saleDate, Contract contract) {
        if (status != IncludedWarrantyStatus.ON_SALE) {
            throw new IllegalStateException("The included warranty is not on sale");
        }
        if (!certificationCurrentAt(saleDate)) {
            throw new IllegalStateException("The certification was not current on the sale date");
        }
        if (contract == null || !id.equals(contract.getIncludedWarrantyId()) || !contract.belongsTo(buyerId)) {
            throw new IllegalStateException("The contract does not belong to this included warranty");
        }
        this.buyerId = buyerId;
        this.soldAt = saleDate;
        this.contractId = contract.getId();
        this.status = IncludedWarrantyStatus.ACTIVE;
    }

    public boolean certificationCurrentAt(Instant at) {
        return certificationValidUntil != null && at != null && at.isBefore(certificationValidUntil);
    }

    /** The certification ended without a sale: no coverage, no premium (design D11). */
    public boolean expireIfUnsold(Instant now) {
        boolean waitingLapsed = status == IncludedWarrantyStatus.ON_SALE && !certificationCurrentAt(now);
        if (!waitingLapsed) {
            return false;
        }
        close(IncludedWarrantyStatus.EXPIRED_UNSOLD, "La certificación venció sin venta", now);
        return true;
    }

    /** The certification was revoked or superseded while waiting: same outcome as an expiry. */
    public void certificationLost(String reason, Instant now) {
        if (status == IncludedWarrantyStatus.ON_SALE || status == IncludedWarrantyStatus.AWAITING_CERTIFICATION) {
            close(IncludedWarrantyStatus.EXPIRED_UNSOLD, reason, now);
        }
    }

    private void close(IncludedWarrantyStatus to, String reason, Instant now) {
        status = to;
        closedAt = now;
        closeReason = reason == null ? null : reason.length() > 300 ? reason.substring(0, 300) : reason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public IncludedWarrantyStatus getStatus() {
        return status;
    }

    public BigDecimal getSurcharge() {
        return surcharge;
    }

    public String getCurrency() {
        return currency;
    }

    public int getPlanMonths() {
        return planMonths;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public UUID getCertificationId() {
        return certificationId;
    }

    public Instant getCertificationValidUntil() {
        return certificationValidUntil;
    }

    public Instant getSoldAt() {
        return soldAt;
    }

    public UUID getBuyerId() {
        return buyerId;
    }

    public UUID getContractId() {
        return contractId;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getCloseReason() {
        return closeReason;
    }
}
