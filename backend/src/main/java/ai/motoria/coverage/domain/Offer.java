package ai.motoria.coverage.domain;

import ai.motoria.common.persistence.AuditableEntity;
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
 * A quote of the insurer (coverages, premium, deductible) or a warranty plan of the provider (months, price, terms),
 * loaded by the operator from the partner's documents in the pilot. A pending offer never activates coverage.
 */
@Entity
@Table(name = "offer", schema = "coverage")
public class Offer extends AuditableEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "label", nullable = false, length = 160)
    private String label;

    @Column(name = "coverages", length = 500)
    private String coverages;

    @Column(name = "plan_months")
    private Integer planMonths;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "deductible", precision = 12, scale = 2)
    private BigDecimal deductible;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "document_url", length = 500)
    private String documentUrl;

    @Column(name = "terms", length = 2000)
    private String terms;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OfferStatus status;

    protected Offer() {
    }

    public static Offer create(UUID requestId, String label, String coverages, Integer planMonths, BigDecimal price,
                               BigDecimal deductible, String currency, Instant validUntil, String documentUrl,
                               String terms) {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("An offer needs a name");
        }
        if (price == null || price.signum() < 0) {
            throw new IllegalArgumentException("An offer needs a price");
        }
        if (documentUrl != null && !documentUrl.isBlank() && !documentUrl.strip().matches("(?i)^https?://\\S+$")) {
            throw new IllegalArgumentException("The document must be an http or https address");
        }
        Offer offer = new Offer();
        offer.id = UUID.randomUUID();
        offer.requestId = Objects.requireNonNull(requestId);
        offer.label = label.strip();
        offer.coverages = coverages == null || coverages.isBlank() ? null : coverages.strip();
        offer.planMonths = planMonths;
        offer.price = price;
        offer.deductible = deductible;
        offer.currency = Objects.requireNonNull(currency);
        offer.validUntil = validUntil;
        offer.documentUrl = documentUrl == null || documentUrl.isBlank() ? null : documentUrl.strip();
        offer.terms = terms == null || terms.isBlank() ? null : terms.strip();
        offer.status = OfferStatus.PENDING;
        return offer;
    }

    public void accept(Instant now) {
        if (status != OfferStatus.PENDING) {
            throw new IllegalStateException("The offer is no longer pending");
        }
        if (validUntil != null && now.isAfter(validUntil)) {
            status = OfferStatus.EXPIRED;
            throw new IllegalStateException("The offer expired");
        }
        status = OfferStatus.ACCEPTED;
    }

    public void decline() {
        if (status == OfferStatus.PENDING) {
            status = OfferStatus.DECLINED;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public String getLabel() {
        return label;
    }

    public String getCoverages() {
        return coverages;
    }

    public Integer getPlanMonths() {
        return planMonths;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public BigDecimal getDeductible() {
        return deductible;
    }

    public String getCurrency() {
        return currency;
    }

    public Instant getValidUntil() {
        return validUntil;
    }

    public String getDocumentUrl() {
        return documentUrl;
    }

    public String getTerms() {
        return terms;
    }

    public OfferStatus getStatus() {
        return status;
    }
}
