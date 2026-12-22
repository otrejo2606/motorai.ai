package ai.motoria.highend.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Segment state of one listing (add-gama-alta-coleccion): whether the rules (or the backoffice) put it in «Gama alta»
 * and why, the seller's premium options and its collection status. The listing module keeps a copy of the three flags
 * that the public needs (high end, collection, price on request).
 */
@Entity
@Table(name = "listing_segment", schema = "highend")
public class ListingSegment extends AuditableEntity {

    @Id
    @Column(name = "listing_id", nullable = false)
    private UUID listingId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "high_end", nullable = false)
    private boolean highEnd;

    /** Names of {@link SegmentReason}; only for the backoffice. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "reasons", nullable = false, columnDefinition = "jsonb")
    private List<String> reasons = new ArrayList<>();

    /** The premium make, the model rule or the keyword that matched. */
    @Column(name = "matched_rule", length = 200)
    private String matchedRule;

    @Enumerated(EnumType.STRING)
    @Column(name = "segment_override", length = 10)
    private SegmentOverride override;

    @Column(name = "override_reason", length = 500)
    private String overrideReason;

    @Column(name = "override_by", length = 255)
    private String overrideBy;

    @Column(name = "override_at")
    private Instant overrideAt;

    @Column(name = "price_on_request", nullable = false)
    private boolean priceOnRequest;

    @Column(name = "verified_buyers_only", nullable = false)
    private boolean verifiedBuyersOnly;

    @Enumerated(EnumType.STRING)
    @Column(name = "collection_status", nullable = false, length = 20)
    private CollectionStatus collectionStatus = CollectionStatus.NONE;

    @Column(name = "collection_note", length = 500)
    private String collectionNote;

    @Column(name = "collection_reviewed_by", length = 255)
    private String collectionReviewedBy;

    @Column(name = "collection_reviewed_at")
    private Instant collectionReviewedAt;

    @Column(name = "evaluated_at")
    private Instant evaluatedAt;

    /** Model year of the listing when the seller marked (or last declared) the collection vehicle. */
    @Column(name = "collection_model_year")
    private Integer collectionModelYear;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected ListingSegment() {
    }

    public static ListingSegment create(UUID listingId, UUID sellerId) {
        ListingSegment segment = new ListingSegment();
        segment.listingId = listingId;
        segment.sellerId = sellerId;
        return segment;
    }

    /** Stores what the rules and the manual decision say. */
    public void applyDecision(SegmentRuleSet.Decision decision, Instant now) {
        highEnd = decision.highEnd();
        reasons = new ArrayList<>(decision.reasons().stream().sorted().map(Enum::name).toList());
        matchedRule = decision.matched() == null || decision.matched().length() <= 200 ? decision.matched()
                : decision.matched().substring(0, 200);
        evaluatedAt = now;
    }

    /** Manual inclusion or exclusion by the backoffice (null clears it); a reason is always required to set one. */
    public void override(SegmentOverride value, String reason, String subject, Instant now) {
        if (value != null && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("A manual decision needs a reason");
        }
        override = value;
        overrideReason = value == null ? null : reason.strip();
        overrideBy = subject;
        overrideAt = now;
    }

    public void changeOptions(boolean priceOnRequestValue, boolean verifiedBuyersOnlyValue) {
        priceOnRequest = priceOnRequestValue;
        verifiedBuyersOnly = verifiedBuyersOnlyValue;
    }

    /** The seller marks the vehicle as a collection one: it waits for the backoffice. */
    public void markCollection() {
        markCollection(true, collectionModelYear);
    }

    /**
     * The seller marks or declares again the collection vehicle. Any change of the declaration or of the model year
     * sends an approved mark back to the backoffice (PENDING): what was approved is not what is shown anymore.
     */
    public void markCollection(boolean declarationChanged, Integer modelYear) {
        boolean yearChanged = !java.util.Objects.equals(collectionModelYear, modelYear);
        if (collectionStatus != CollectionStatus.APPROVED || declarationChanged || yearChanged) {
            backToReview();
        }
        collectionModelYear = modelYear;
    }

    /**
     * The listing's model year changed after the mark (an edit of the listing): an approved or rejected mark goes back
     * to review. A mark stored before the year was recorded only records it.
     */
    public boolean checkModelYear(Integer modelYear) {
        if (collectionStatus == CollectionStatus.NONE) {
            return false;
        }
        if (collectionModelYear == null) {
            collectionModelYear = modelYear;
            return false;
        }
        if (java.util.Objects.equals(collectionModelYear, modelYear)) {
            return false;
        }
        collectionModelYear = modelYear;
        if (collectionStatus == CollectionStatus.PENDING) {
            return false;
        }
        backToReview();
        return true;
    }

    private void backToReview() {
        collectionStatus = CollectionStatus.PENDING;
        collectionNote = null;
        collectionReviewedBy = null;
        collectionReviewedAt = null;
    }

    /** The seller withdraws the mark (also an approved one). */
    public void unmarkCollection() {
        collectionStatus = CollectionStatus.NONE;
    }

    /** Approves or rejects (also revokes an approved) collection mark, with a note. */
    public void reviewCollection(boolean approve, String note, String subject, Instant now) {
        if (collectionStatus == CollectionStatus.NONE) {
            throw new IllegalStateException("The seller did not mark it as a collection vehicle");
        }
        if (!approve && (note == null || note.isBlank())) {
            throw new IllegalArgumentException("A rejection needs a reason");
        }
        collectionStatus = approve ? CollectionStatus.APPROVED : CollectionStatus.REJECTED;
        collectionNote = note == null || note.isBlank() ? null : note.strip();
        collectionReviewedBy = subject;
        collectionReviewedAt = now;
    }

    public boolean isCollection() {
        return collectionStatus == CollectionStatus.APPROVED;
    }

    /** «Precio a consultar» and «Solo compradores verificados» only apply to a premium or collection listing. */
    public boolean premium() {
        return highEnd || isCollection();
    }

    public boolean effectivePriceOnRequest() {
        return priceOnRequest && premium();
    }

    public boolean effectiveVerifiedBuyersOnly() {
        return verifiedBuyersOnly && premium();
    }

    public Set<SegmentReason> reasonSet() {
        EnumSet<SegmentReason> set = EnumSet.noneOf(SegmentReason.class);
        reasons.forEach(name -> set.add(SegmentReason.valueOf(name)));
        return set;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getSellerId() {
        return sellerId;
    }

    public boolean isHighEnd() {
        return highEnd;
    }

    public List<String> getReasons() {
        return List.copyOf(reasons);
    }

    public String getMatchedRule() {
        return matchedRule;
    }

    public SegmentOverride getOverride() {
        return override;
    }

    public String getOverrideReason() {
        return overrideReason;
    }

    public String getOverrideBy() {
        return overrideBy;
    }

    public Instant getOverrideAt() {
        return overrideAt;
    }

    public boolean isPriceOnRequest() {
        return priceOnRequest;
    }

    public boolean isVerifiedBuyersOnly() {
        return verifiedBuyersOnly;
    }

    public CollectionStatus getCollectionStatus() {
        return collectionStatus;
    }

    public String getCollectionNote() {
        return collectionNote;
    }

    public String getCollectionReviewedBy() {
        return collectionReviewedBy;
    }

    public Instant getCollectionReviewedAt() {
        return collectionReviewedAt;
    }

    public Integer getCollectionModelYear() {
        return collectionModelYear;
    }

    public Instant getEvaluatedAt() {
        return evaluatedAt;
    }
}
