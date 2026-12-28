package ai.motoria.promotion.domain;

import ai.motoria.common.persistence.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A post for one of Motoria's social networks about one listing (add-promocion-redes, design D3). The transitions are
 * guarded here: the caption changes only in draft, and only an approved post can be published.
 */
@Entity
@Table(name = "social_post", schema = "promotion")
public class SocialPost extends AuditableEntity {

    public static final int MAX_CAPTION = 2200;
    private static final int MAX_ERROR = 500;

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    /** Null for a roundup (add-captacion-mercado D9), which lists several listings in {@code listingIds}. */
    @Column(name = "listing_id")
    private UUID listingId;

    @Column(name = "kind", nullable = false, length = 20)
    private String kind = "LISTING";

    @Enumerated(EnumType.STRING)
    @Column(name = "theme", length = 30)
    private RoundupTheme theme;

    /** Comma-separated listing ids of a roundup, in carousel order. */
    @Column(name = "listing_ids")
    private String listingIds;

    @Column(name = "promotion_id")
    private UUID promotionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "network", nullable = false, length = 20)
    private SocialNetwork network;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SocialPostStatus status;

    @Column(name = "caption", nullable = false, length = MAX_CAPTION)
    private String caption;

    /** Public URLs of the images, one per line, in carousel order. */
    @Column(name = "image_urls")
    private String imageUrls;

    @Column(name = "external_id", length = 200)
    private String externalId;

    @Column(name = "external_url", length = 500)
    private String externalUrl;

    @Column(name = "error", length = MAX_ERROR)
    private String error;

    @Column(name = "rejection_reason", length = 300)
    private String rejectionReason;

    @Column(name = "reviewed_by", length = 255)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "published_by", length = 255)
    private String publishedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected SocialPost() {
    }

    public static SocialPost pendingRender(UUID listingId, UUID promotionId, SocialNetwork network, String caption) {
        SocialPost post = new SocialPost();
        post.id = UUID.randomUUID();
        post.listingId = Objects.requireNonNull(listingId);
        post.promotionId = promotionId;
        post.network = Objects.requireNonNull(network);
        post.status = SocialPostStatus.PENDING_RENDER;
        post.caption = limit(Objects.requireNonNull(caption), MAX_CAPTION);
        return post;
    }

    /** A weekly roundup of several published listings (add-captacion-mercado D9). */
    public static SocialPost pendingRoundup(RoundupTheme theme, List<UUID> listings, SocialNetwork network,
                                            String caption) {
        if (listings == null || listings.isEmpty()) {
            throw new IllegalArgumentException("A roundup needs listings");
        }
        SocialPost post = new SocialPost();
        post.id = UUID.randomUUID();
        post.kind = "ROUNDUP";
        post.theme = Objects.requireNonNull(theme);
        post.listingIds = String.join(",", listings.stream().map(UUID::toString).toList());
        post.network = Objects.requireNonNull(network);
        post.status = SocialPostStatus.PENDING_RENDER;
        post.caption = limit(Objects.requireNonNull(caption), MAX_CAPTION);
        return post;
    }

    public boolean isRoundup() {
        return "ROUNDUP".equals(kind);
    }

    /** The listing the post is about; for a roundup, the first one listed. */
    public UUID leadListingId() {
        if (listingId != null) {
            return listingId;
        }
        List<UUID> ids = getListingIds();
        return ids.isEmpty() ? null : ids.get(0);
    }

    public List<UUID> getListingIds() {
        if (listingIds == null || listingIds.isBlank()) {
            return listingId == null ? List.of() : List.of(listingId);
        }
        return Arrays.stream(listingIds.split(",")).map(String::trim).filter(v -> !v.isEmpty()).map(UUID::fromString)
                .toList();
    }

    public String getKind() {
        return kind;
    }

    public RoundupTheme getTheme() {
        return theme;
    }

    /** Images can be (re)generated before publication; new images always need a new approval. */
    public boolean canRender() {
        return EnumSet.of(SocialPostStatus.PENDING_RENDER, SocialPostStatus.DRAFT, SocialPostStatus.FAILED).contains(status);
    }

    public void rendered(List<String> urls) {
        requireStatus(EnumSet.of(SocialPostStatus.PENDING_RENDER, SocialPostStatus.DRAFT, SocialPostStatus.FAILED));
        if (urls == null || urls.isEmpty()) {
            throw new IllegalArgumentException("At least one image is required");
        }
        imageUrls = String.join("\n", urls);
        status = SocialPostStatus.DRAFT;
        error = null;
        reviewedBy = null;
        reviewedAt = null;
    }

    public void renderFailed(String message) {
        requireStatus(EnumSet.of(SocialPostStatus.PENDING_RENDER, SocialPostStatus.DRAFT, SocialPostStatus.FAILED));
        status = SocialPostStatus.FAILED;
        error = limit("render: " + message, MAX_ERROR);
    }

    public void editCaption(String newCaption) {
        requireStatus(EnumSet.of(SocialPostStatus.DRAFT));
        String trimmed = Objects.requireNonNull(newCaption).strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_CAPTION) {
            throw new IllegalArgumentException("Invalid caption length");
        }
        caption = trimmed;
    }

    public void approve(String reviewer, Instant now) {
        requireStatus(EnumSet.of(SocialPostStatus.DRAFT));
        if (images().isEmpty()) {
            throw new IllegalStateException("A post without images cannot be approved");
        }
        status = SocialPostStatus.APPROVED;
        reviewedBy = Objects.requireNonNull(reviewer);
        reviewedAt = now;
    }

    public void reject(String reviewer, String reason, Instant now) {
        requireStatus(EnumSet.of(SocialPostStatus.PENDING_RENDER, SocialPostStatus.DRAFT, SocialPostStatus.APPROVED,
                SocialPostStatus.FAILED));
        status = SocialPostStatus.REJECTED;
        rejectionReason = limit(Objects.requireNonNull(reason).strip(), 300);
        reviewedBy = Objects.requireNonNull(reviewer);
        reviewedAt = now;
    }

    /** Ready to leave Motoria: approved by a person (or approved before a failed attempt) and with its images. */
    public boolean canPublish() {
        return (status == SocialPostStatus.APPROVED || (status == SocialPostStatus.FAILED && reviewedBy != null))
                && !images().isEmpty();
    }

    public void published(String publisher, String newExternalId, String newExternalUrl, Instant now) {
        if (!canPublish()) {
            throw new IllegalStateException("The post is not approved");
        }
        status = SocialPostStatus.PUBLISHED;
        externalId = newExternalId == null ? null : limit(newExternalId, 200);
        externalUrl = newExternalUrl == null ? null : limit(newExternalUrl, 500);
        publishedBy = Objects.requireNonNull(publisher);
        publishedAt = now;
        error = null;
    }

    public void publishFailed(String message) {
        if (!canPublish()) {
            throw new IllegalStateException("The post is not approved");
        }
        status = SocialPostStatus.FAILED;
        error = limit(message, MAX_ERROR);
    }

    public List<String> images() {
        if (imageUrls == null || imageUrls.isBlank()) {
            return List.of();
        }
        return Arrays.stream(imageUrls.split("\n")).filter(value -> !value.isBlank()).toList();
    }

    private void requireStatus(Set<SocialPostStatus> allowed) {
        if (!allowed.contains(status)) {
            throw new IllegalStateException("Invalid transition from " + status);
        }
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    public UUID getId() {
        return id;
    }

    public UUID getListingId() {
        return listingId;
    }

    public UUID getPromotionId() {
        return promotionId;
    }

    public SocialNetwork getNetwork() {
        return network;
    }

    public SocialPostStatus getStatus() {
        return status;
    }

    public String getCaption() {
        return caption;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getExternalUrl() {
        return externalUrl;
    }

    public String getError() {
        return error;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public String getReviewedBy() {
        return reviewedBy;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public String getPublishedBy() {
        return publishedBy;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }
}
