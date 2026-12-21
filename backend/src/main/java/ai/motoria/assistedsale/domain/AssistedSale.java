package ai.motoria.assistedsale.domain;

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
 * A request of assisted sale for one listing (add-plan-maestro-comercial D6). The accepted terms are copied here with
 * their version and date. Transitions are guarded here and repeated by CHECK constraints in V79; an invalid one throws
 * {@link IllegalStateException}. The commission is fixed only at a confirmed closing and charged only when positive.
 */
@Entity
@Table(name = "sale_request", schema = "assisted_sale")
public class AssistedSale extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "listing_id", nullable = false, updatable = false)
    private UUID listingId;

    @Column(name = "listing_code", nullable = false, length = 14)
    private String listingCode;

    @Column(name = "listing_title", nullable = false, length = 160)
    private String listingTitle;

    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;

    @Column(name = "seller_kind", nullable = false, length = 10, updatable = false)
    private String sellerKind;

    @Column(name = "plate", length = 20)
    private String plate;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private AssistedSaleStatus status;

    @Column(name = "terms_version", nullable = false, length = 20, updatable = false)
    private String termsVersion;

    @Column(name = "terms_accepted_at", nullable = false, updatable = false)
    private Instant termsAcceptedAt;

    @Column(name = "rate", nullable = false, precision = 6, scale = 4, updatable = false)
    private BigDecimal rate;

    @Column(name = "min_fee", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal minFee;

    @Column(name = "max_fee", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal maxFee;

    @Column(name = "fee_currency", nullable = false, length = 3, updatable = false)
    private String feeCurrency;

    @Column(name = "attribution_days", nullable = false, updatable = false)
    private int attributionDays;

    @Column(name = "credit_amount", nullable = false, precision = 12, scale = 2, updatable = false)
    private BigDecimal creditAmount;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "accepted_by", length = 255)
    private String acceptedBy;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by", length = 255)
    private String closedBy;

    @Column(name = "final_price", precision = 18, scale = 2)
    private BigDecimal finalPrice;

    @Column(name = "final_currency", length = 3)
    private String finalCurrency;

    @Column(name = "exchange_rate", precision = 12, scale = 4)
    private BigDecimal exchangeRate;

    @Column(name = "final_price_fee", precision = 18, scale = 2)
    private BigDecimal finalPriceFee;

    @Column(name = "evidence", length = 1000)
    private String evidence;

    @Column(name = "buyer_lead_id")
    private UUID buyerLeadId;

    @Column(name = "attributed")
    private Boolean attributed;

    @Column(name = "credit_applied")
    private Boolean creditApplied;

    @Column(name = "gross_fee", precision = 12, scale = 2)
    private BigDecimal grossFee;

    @Column(name = "commission", precision = 12, scale = 2)
    private BigDecimal commission;

    @Column(name = "charge_id")
    private UUID chargeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_status", length = 15)
    private CommissionChargeStatus chargeStatus;

    @Column(name = "charge_paid_at")
    private Instant chargePaidAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancelled_by", length = 255)
    private String cancelledBy;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected AssistedSale() {
    }

    /** Data of the closing confirmed by the backoffice. */
    public record Closing(BigDecimal finalPrice, String finalCurrency, BigDecimal exchangeRate, BigDecimal finalPriceFee,
                          String evidence, UUID buyerLeadId, boolean attributed, boolean creditApplied,
                          AssistedSaleCommission.Result result, String operator, Instant at) {
    }

    public static AssistedSale request(UUID listingId, String listingCode, String listingTitle, UUID sellerId,
                                       boolean dealer, String plate, AssistedSaleTerms terms, Instant now) {
        AssistedSale sale = new AssistedSale();
        sale.id = UUID.randomUUID();
        sale.listingId = Objects.requireNonNull(listingId);
        sale.listingCode = Objects.requireNonNull(listingCode);
        sale.listingTitle = cut(listingTitle == null || listingTitle.isBlank() ? listingCode : listingTitle, 160);
        sale.sellerId = Objects.requireNonNull(sellerId);
        sale.sellerKind = dealer ? "DEALER" : "PRIVATE";
        sale.plate = plate;
        sale.status = AssistedSaleStatus.REQUESTED;
        sale.termsVersion = terms.version();
        sale.termsAcceptedAt = Objects.requireNonNull(now);
        sale.rate = terms.rate();
        sale.minFee = terms.minFee();
        sale.maxFee = terms.maxFee();
        sale.feeCurrency = terms.currency();
        sale.attributionDays = terms.attributionDays();
        sale.creditAmount = terms.credit();
        return sale;
    }

    public AssistedSaleTerms terms() {
        return new AssistedSaleTerms(termsVersion, rate, minFee, maxFee, feeCurrency, attributionDays, creditAmount);
    }

    /** Motoria takes the service. */
    public void accept(String operator, Instant now) {
        if (status != AssistedSaleStatus.REQUESTED) {
            throw new IllegalStateException("Only a requested sale can be accepted");
        }
        status = AssistedSaleStatus.ACTIVE;
        acceptedAt = now;
        acceptedBy = Objects.requireNonNull(operator);
    }

    /** Buyers are registered only while Motoria works on the sale. */
    public void assertActive() {
        if (status != AssistedSaleStatus.ACTIVE) {
            throw new IllegalStateException("The sale is not active");
        }
    }

    /** Confirmed closing. The commission stays fixed; it is charged only when positive. */
    public void close(Closing closing) {
        assertActive();
        if (closing.evidence() == null || closing.evidence().isBlank()) {
            throw new IllegalArgumentException("The closing needs evidence");
        }
        status = AssistedSaleStatus.CLOSED;
        closedAt = closing.at();
        closedBy = Objects.requireNonNull(closing.operator());
        finalPrice = closing.finalPrice();
        finalCurrency = closing.finalCurrency();
        exchangeRate = closing.exchangeRate();
        finalPriceFee = closing.finalPriceFee();
        evidence = cut(closing.evidence().strip(), 1000);
        buyerLeadId = closing.buyerLeadId();
        attributed = closing.attributed();
        creditApplied = closing.creditApplied() && closing.result().credit().signum() > 0;
        grossFee = closing.result().gross();
        commission = closing.result().commission();
        chargeStatus = CommissionChargeStatus.NONE;
    }

    /** Whether the commission still has to be charged (positive and not paid nor pending). */
    public boolean chargeable() {
        return status == AssistedSaleStatus.CLOSED && commission != null && commission.signum() > 0
                && (chargeStatus == CommissionChargeStatus.NONE || chargeStatus == CommissionChargeStatus.UNPAID
                || chargeStatus == CommissionChargeStatus.NO_PROVIDER);
    }

    public void chargeOpened(UUID charge) {
        if (!chargeable()) {
            throw new IllegalStateException("Nothing to charge");
        }
        chargeId = Objects.requireNonNull(charge);
        chargeStatus = CommissionChargeStatus.PENDING;
    }

    public void noPaymentProvider() {
        if (!chargeable()) {
            throw new IllegalStateException("Nothing to charge");
        }
        chargeStatus = CommissionChargeStatus.NO_PROVIDER;
    }

    /** @return false when the charge is not the current one of this sale */
    public boolean chargePaid(UUID charge, Instant now) {
        if (chargeId == null || !chargeId.equals(charge) || chargeStatus != CommissionChargeStatus.PENDING) {
            return false;
        }
        chargeStatus = CommissionChargeStatus.PAID;
        chargePaidAt = now;
        return true;
    }

    public void chargeUnpaid(UUID charge) {
        if (chargeId != null && chargeId.equals(charge) && chargeStatus == CommissionChargeStatus.PENDING) {
            chargeStatus = CommissionChargeStatus.UNPAID;
        }
    }

    /** Cancelled with a reason, before the closing (by the seller or the backoffice). */
    public void cancel(String reason, String by, Instant now) {
        if (!status.isOpen()) {
            throw new IllegalStateException("Only an open sale can be cancelled");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required");
        }
        status = AssistedSaleStatus.CANCELLED;
        cancelledAt = now;
        cancelledBy = Objects.requireNonNull(by);
        cancelReason = cut(reason.strip(), 300);
    }

    private static String cut(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public String getListingCode() {
        return listingCode;
    }

    public String getListingTitle() {
        return listingTitle;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public String getSellerKind() {
        return sellerKind;
    }

    public String getPlate() {
        return plate;
    }

    public AssistedSaleStatus getStatus() {
        return status;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public BigDecimal getRate() {
        return rate;
    }

    public BigDecimal getMinFee() {
        return minFee;
    }

    public BigDecimal getMaxFee() {
        return maxFee;
    }

    public String getFeeCurrency() {
        return feeCurrency;
    }

    public int getAttributionDays() {
        return attributionDays;
    }

    public BigDecimal getCreditAmount() {
        return creditAmount;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }

    public String getAcceptedBy() {
        return acceptedBy;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getClosedBy() {
        return closedBy;
    }

    public BigDecimal getFinalPrice() {
        return finalPrice;
    }

    public String getFinalCurrency() {
        return finalCurrency;
    }

    public BigDecimal getExchangeRate() {
        return exchangeRate;
    }

    public BigDecimal getFinalPriceFee() {
        return finalPriceFee;
    }

    public String getEvidence() {
        return evidence;
    }

    public UUID getBuyerLeadId() {
        return buyerLeadId;
    }

    public Boolean getAttributed() {
        return attributed;
    }

    public Boolean getCreditApplied() {
        return creditApplied;
    }

    public BigDecimal getGrossFee() {
        return grossFee;
    }

    public BigDecimal getCommission() {
        return commission;
    }

    public UUID getChargeId() {
        return chargeId;
    }

    public CommissionChargeStatus getChargeStatus() {
        return chargeStatus;
    }

    public Instant getChargePaidAt() {
        return chargePaidAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancelledBy() {
        return cancelledBy;
    }

    public String getCancelReason() {
        return cancelReason;
    }
}
