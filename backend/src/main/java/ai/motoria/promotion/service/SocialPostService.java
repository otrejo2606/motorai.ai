package ai.motoria.promotion.service;

import ai.motoria.promotion.domain.RoundupTheme;
import java.math.BigDecimal;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.promotion.domain.SocialNetwork;
import ai.motoria.promotion.domain.SocialPost;
import ai.motoria.promotion.domain.SocialPostStatus;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.exception.PromotionErrorCodes;
import ai.motoria.promotion.integration.SocialImageRenderer;
import ai.motoria.promotion.integration.SocialPublishException;
import ai.motoria.promotion.integration.SocialPublisher;
import ai.motoria.promotion.integration.SocialPublishers;
import ai.motoria.promotion.repository.SocialPostRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Social posts of Motoria's own accounts (add-promocion-redes, design D3/D4). A paid placement creates one draft per
 * configured network; images are generated from the public photos; a person of the backoffice reviews, edits and
 * approves; only then is it published (by API or by hand). Nothing leaves Motoria without approval.
 */
@ApplicationScoped
public class SocialPostService {

    /** Angles that sell a car, in carousel order. VIN, odometer, engine bay and tires never go to social networks. */
    static final List<String> SOCIAL_SLOTS = List.of("FRONT_LEFT", "FRONT", "FRONT_RIGHT", "REAR_LEFT", "REAR_RIGHT",
            "REAR", "INTERIOR_FRONT", "LEFT", "RIGHT", "INTERIOR_REAR");
    static final int MAX_PHOTOS = 8;
    private static final long MAX_PHOTO_BYTES = 15L * 1024 * 1024;
    private static final int MAX_PAGE_SIZE = 50;

    @Inject
    SocialPostRepository postRepository;

    @Inject
    ListingPromotionPort listingPort;

    @Inject
    MediaPort mediaPort;

    @Inject
    PromotionSettings settings;

    @Inject
    SocialPublishers publishers;

    @Inject
    CurrentUser currentUser;

    /** Called in the transaction of the payment: drafts wait for the render job. Idempotent per network. */
    public void createDraftsForPromotion(UUID promotionId, ListingPromotionSnapshot listing) {
        for (SocialNetwork network : settings.networks()) {
            if (!postRepository.existsForPromotion(promotionId, network)) {
                postRepository.persist(SocialPost.pendingRender(listing.listingId(), promotionId, network,
                        caption(listing, network, true)));
            }
        }
    }

    @Audited
    @Transactional
    public PromotionViews.SocialPost create(UUID listingId, SocialNetwork network) {
        ListingPromotionSnapshot listing = publishedListing(listingId);
        SocialPost post = SocialPost.pendingRender(listingId, null, network,
                caption(listing, network, listing.featuredUntil() != null));
        postRepository.persist(post);
        renderInto(post, listing);
        return toView(post, listing);
    }

    public PageResponse<PromotionViews.SocialPost> list(SocialPostStatus status, SocialNetwork network, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        List<PromotionViews.SocialPost> items = postRepository.page(status, network, safePage, safeSize).stream()
                .map(post -> toView(post, lookup(post)))
                .toList();
        return new PageResponse<>(items, safePage, safeSize, postRepository.countMatching(status, network));
    }

    public PromotionViews.SocialPost get(UUID postId) {
        SocialPost post = postRepository.findByIdOptional(postId).orElseThrow(SocialPostService::notFound);
        return toView(post, lookup(post));
    }

    @Audited
    @Transactional
    public PromotionViews.SocialPost editCaption(UUID postId, String caption) {
        return change(postId, post -> post.editCaption(caption));
    }

    /** Regenerates the images from the current listing; the post goes back to draft and needs a new approval. */
    @Audited
    @Transactional
    public PromotionViews.SocialPost render(UUID postId) {
        SocialPost post = locked(postId);
        if (!post.canRender()) {
            throw invalidState();
        }
        if (post.isRoundup()) {
            renderRoundupInto(post);
            return toView(post, null);
        }
        ListingPromotionSnapshot listing = publishedListing(post.getListingId());
        renderInto(post, listing);
        return toView(post, listing);
    }

    /** Used by {@link SocialPostRenderJob}: never throws for a listing that changed, the post is marked failed. */
    @Transactional
    public void renderPending(UUID postId) {
        SocialPost post = postRepository.findByIdOptional(postId, LockModeType.PESSIMISTIC_WRITE).orElse(null);
        if (post == null || post.getStatus() != SocialPostStatus.PENDING_RENDER) {
            return;
        }
        if (post.isRoundup()) {
            renderRoundupInto(post);
            return;
        }
        Optional<ListingPromotionSnapshot> listing = listingPort.find(post.getListingId());
        if (listing.isEmpty() || !listing.get().isPublished()) {
            post.renderFailed("the listing is no longer published");
            return;
        }
        renderInto(post, listing.get());
    }

    @Audited
    @Transactional
    public PromotionViews.SocialPost approve(UUID postId) {
        SocialPost post = locked(postId);
        ListingPromotionSnapshot listing = post.isRoundup() ? null : publishedListing(post.getListingId());
        guard(() -> post.approve(reviewer(), Instant.now()));
        return toView(post, listing);
    }

    @Audited
    @Transactional
    public PromotionViews.SocialPost reject(UUID postId, String reason) {
        return change(postId, post -> post.reject(reviewer(), reason, Instant.now()));
    }

    /**
     * Publishes through the API of the network. A refusal of the network is stored on the post (status FAILED, it can
     * be retried); it is not an error of this request.
     */
    @Audited
    @Transactional
    public PromotionViews.SocialPost publish(UUID postId) {
        SocialPost post = locked(postId);
        if (!post.canPublish()) {
            throw invalidState();
        }
        ListingPromotionSnapshot listing = post.isRoundup() ? null : publishedListing(post.getListingId());
        SocialPublisher publisher = publishers.forNetwork(post.getNetwork())
                .orElseThrow(() -> new BusinessRuleException(PromotionErrorCodes.SOCIAL_PUBLISHER_MANUAL,
                        "This network is published by hand: post it and record the link"));
        try {
            SocialPublisher.Result result = publisher.publish(post.getNetwork(), post.getCaption(), post.images());
            post.published(publisher.name() + ":" + reviewer(), result.externalId(), result.externalUrl(),
                    Instant.now());
            Log.infov("promotion.social.published post={0} network={1}", post.getId(), post.getNetwork());
        } catch (SocialPublishException exception) {
            post.publishFailed(exception.getMessage());
            Log.warnv("promotion.social.publish-failed post={0} network={1}: {2}", post.getId(), post.getNetwork(),
                    exception.getMessage());
        }
        return toView(post, listing);
    }

    /** The post was published by hand in the network; the link is recorded (https only). */
    @Audited
    @Transactional
    public PromotionViews.SocialPost markPublished(UUID postId, String externalUrl) {
        String url = safeUrl(externalUrl);
        return change(postId, post -> {
            if (!post.canPublish()) {
                throw invalidState();
            }
            post.published("manual:" + reviewer(), null, url, Instant.now());
        });
    }

    static String safeUrl(String value) {
        try {
            URI uri = new URI(Objects.requireNonNull(value).strip());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getHost().isBlank()
                    || uri.getUserInfo() != null) {
                throw new IllegalArgumentException();
            }
            return uri.toString();
        } catch (Exception exception) {
            throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_POST_INVALID_URL,
                    "The link must be an https address");
        }
    }

    private PromotionViews.SocialPost change(UUID postId, Consumer<SocialPost> action) {
        SocialPost post = locked(postId);
        guard(() -> action.accept(post));
        return toView(post, lookup(post));
    }

    private void renderInto(SocialPost post, ListingPromotionSnapshot listing) {
        List<byte[]> photos = new ArrayList<>();
        for (ListingPromotionSnapshot.Photo photo : socialPhotos(listing)) {
            try {
                photos.add(mediaPort.readPublicCopy(photo.mediaId(), "SOCIAL_POST"));
            } catch (RuntimeException exception) {
                Log.warnv("promotion.social.photo-unreadable post={0} slot={1}", post.getId(), photo.slot());
            }
        }
        try {
            List<byte[]> images = SocialImageRenderer.render(content(listing), photos, post.getNetwork().aspect());
            String batch = Long.toString(Instant.now().toEpochMilli(), 36);
            List<String> urls = new ArrayList<>();
            for (int index = 0; index < images.size(); index++) {
                urls.add(mediaPort.publishPublicImage(
                        "social/" + post.getId() + "/" + batch + "-" + (index + 1) + ".jpg", images.get(index)));
            }
            post.rendered(urls);
        } catch (RuntimeException exception) {
            Log.warnv(exception, "promotion.social.render-failed post={0}", post.getId());
            post.renderFailed(exception.getClass().getSimpleName());
        }
    }

    static List<ListingPromotionSnapshot.Photo> socialPhotos(ListingPromotionSnapshot listing) {
        return listing.photos().stream()
                .filter(photo -> SOCIAL_SLOTS.contains(photo.slot()))
                .sorted(Comparator.comparingInt(photo -> SOCIAL_SLOTS.indexOf(photo.slot())))
                .limit(MAX_PHOTOS)
                .toList();
    }

    SocialImageRenderer.Content content(ListingPromotionSnapshot listing) {
        List<String> facts = Stream.of(
                        listing.modelYear() == null ? null : String.valueOf(listing.modelYear()),
                        SocialLabels.kilometres(listing.mileage()),
                        SocialLabels.transmission(listing.transmission()),
                        SocialLabels.province(listing.province()))
                .filter(Objects::nonNull)
                .toList();
        List<String[]> details = new ArrayList<>();
        addDetail(details, "Año", listing.modelYear() == null ? null : String.valueOf(listing.modelYear()));
        addDetail(details, "Kilometraje", SocialLabels.kilometres(listing.mileage()));
        addDetail(details, "Transmisión", SocialLabels.transmission(listing.transmission()));
        addDetail(details, "Combustible", SocialLabels.fuel(listing.fuel()));
        addDetail(details, "Provincia", SocialLabels.province(listing.province()));
        addDetail(details, "Marca", listing.brand());
        addDetail(details, "Modelo", listing.model());
        String link = settings.listingUrl(listing.listingId()).replaceFirst("^https?://", "");
        return new SocialImageRenderer.Content(listing.title(), SocialLabels.price(listing.price(), listing.currency()),
                facts, details, SocialLabels.certification(listing.certificationLevel()),
                listing.featuredUntil() != null, link);
    }

    private static void addDetail(List<String[]> details, String label, String value) {
        if (value != null && !value.isBlank()) {
            details.add(new String[]{label, value});
        }
    }

    private String caption(ListingPromotionSnapshot listing, SocialNetwork network, boolean featured) {
        return SocialCaptionBuilder.build(listing, network, settings.listingUrl(listing.listingId()),
                settings.hashtags(), featured);
    }

    private ListingPromotionSnapshot publishedListing(UUID listingId) {
        ListingPromotionSnapshot listing = listingPort.find(listingId)
                .orElseThrow(() -> new NotFoundException(PromotionErrorCodes.LISTING_NOT_FOUND, "Listing not found"));
        if (!listing.isPublished()) {
            throw new InvalidStateException(PromotionErrorCodes.SOCIAL_POST_LISTING_NOT_PUBLISHED,
                    "The listing is no longer published");
        }
        return listing;
    }

    private SocialPost locked(UUID postId) {
        return postRepository.findByIdOptional(postId, LockModeType.PESSIMISTIC_WRITE)
                .orElseThrow(SocialPostService::notFound);
    }

    private static void guard(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException exception) {
            throw invalidState();
        } catch (IllegalArgumentException exception) {
            throw new BusinessRuleException(PromotionErrorCodes.SOCIAL_POST_INVALID_STATE, exception.getMessage());
        }
    }

    private String reviewer() {
        return currentUser.id().toString();
    }

    private static NotFoundException notFound() {
        return new NotFoundException(PromotionErrorCodes.SOCIAL_POST_NOT_FOUND, "Social post not found");
    }

    private static InvalidStateException invalidState() {
        return new InvalidStateException(PromotionErrorCodes.SOCIAL_POST_INVALID_STATE,
                "The post cannot change from its current status");
    }

    PromotionViews.SocialPost toView(SocialPost post, ListingPromotionSnapshot listing) {
        return new PromotionViews.SocialPost(post.getId(), post.getListingId(),
                listing == null || post.isRoundup() ? null : listing.title(), post.getPromotionId(), post.getNetwork(), post.getStatus(),
                post.getCaption(), post.images(), post.getNetwork().aspect(),
                publishers.nameFor(post.getNetwork()).toLowerCase(Locale.ROOT), post.getExternalId(),
                post.getExternalUrl(), post.getError(), post.getRejectionReason(), post.getCreatedAt(),
                post.getCreatedBy(), post.getReviewedBy(), post.getReviewedAt(), post.getPublishedAt(),
                post.getKind(), post.getTheme() == null ? null : post.getTheme().name(), post.getListingIds());
    }

    // ---------- add-captacion-mercado D9: weekly roundups ----------

    static final int ROUNDUP_MAX = 5;
    static final int ROUNDUP_MIN = 2;

    /** Creates a roundup draft with up to five published listings of the theme; it is rendered by the job. */
    @Audited
    @Transactional
    public PromotionViews.SocialPost createRoundup(RoundupTheme theme, SocialNetwork network) {
        List<UUID> ids = listingPort.roundupCandidates(theme.name(), roundupBudget, settings.currency(), ROUNDUP_MAX);
        if (ids.size() < ROUNDUP_MIN) {
            throw new BusinessRuleException(PromotionErrorCodes.ROUNDUP_NOT_ENOUGH_LISTINGS,
                    "There are not enough published listings for this roundup");
        }
        SocialPost post = SocialPost.pendingRoundup(theme, ids, network, roundupCaption(theme, ids.size()));
        postRepository.persist(post);
        return toView(post, null);
    }

    /** Weekly job: one roundup per configured network, skipped when there are not enough listings. */
    @Transactional
    public int createWeeklyRoundups(RoundupTheme theme) {
        List<UUID> ids = listingPort.roundupCandidates(theme.name(), roundupBudget, settings.currency(), ROUNDUP_MAX);
        if (ids.size() < ROUNDUP_MIN) {
            return 0;
        }
        int created = 0;
        for (SocialNetwork network : settings.networks()) {
            postRepository.persist(SocialPost.pendingRoundup(theme, ids, network, roundupCaption(theme, ids.size())));
            created++;
        }
        return created;
    }

    @ConfigProperty(name = "motoria.promotion.roundup.budget", defaultValue = "8000000")
    BigDecimal roundupBudget;

    private void renderRoundupInto(SocialPost post) {
        List<SocialImageRenderer.Content> items = new ArrayList<>();
        List<byte[]> covers = new ArrayList<>();
        for (UUID id : post.getListingIds()) {
            Optional<ListingPromotionSnapshot> found = listingPort.find(id);
            if (found.isEmpty() || !found.get().isPublished()) {
                continue;
            }
            items.add(content(found.get()));
            byte[] cover = null;
            List<ListingPromotionSnapshot.Photo> photos = socialPhotos(found.get());
            if (!photos.isEmpty()) {
                try {
                    cover = mediaPort.readPublicCopy(photos.get(0).mediaId(), "SOCIAL_POST");
                } catch (RuntimeException exception) {
                    Log.warnv("promotion.social.photo-unreadable post={0} listing={1}", post.getId(), id);
                }
            }
            covers.add(cover);
        }
        if (items.size() < ROUNDUP_MIN) {
            post.renderFailed("not enough published listings");
            return;
        }
        try {
            List<byte[]> images = SocialImageRenderer.renderRoundup(roundupHeading(post.getTheme()),
                    roundupSubtitle(post.getTheme()), items, covers, post.getNetwork().aspect(),
                    settings.portalBaseUrl().replaceFirst("^https?://", ""));
            String batch = Long.toString(Instant.now().toEpochMilli(), 36);
            List<String> urls = new ArrayList<>();
            for (int index = 0; index < images.size(); index++) {
                urls.add(mediaPort.publishPublicImage(
                        "social/" + post.getId() + "/" + batch + "-" + (index + 1) + ".jpg", images.get(index)));
            }
            post.rendered(urls);
        } catch (RuntimeException exception) {
            Log.warnv(exception, "promotion.social.render-failed post={0}", post.getId());
            post.renderFailed(exception.getClass().getSimpleName());
        }
    }

    private ListingPromotionSnapshot lookup(SocialPost post) {
        return post.isRoundup() ? null : listingPort.find(post.getListingId()).orElse(null);
    }

    static String roundupHeading(RoundupTheme theme) {
        return switch (theme) {
            case CERTIFIED_WEEK -> "Certificados de la semana";
            case UNDER_BUDGET -> "Buenos carros con presupuesto";
            case NEW_THIS_WEEK -> "Recién llegados a Motoria";
        };
    }

    String roundupSubtitle(RoundupTheme theme) {
        return switch (theme) {
            case CERTIFIED_WEEK -> "Revisados por talleres aliados";
            case UNDER_BUDGET -> "Hasta " + SocialLabels.price(roundupBudget, settings.currency());
            case NEW_THIS_WEEK -> "Publicados en los últimos 7 días";
        };
    }

    private String roundupCaption(RoundupTheme theme, int count) {
        String caption = roundupHeading(theme) + " 🚗\n\n" + count + " opciones con vendedor verificado y placa consultada. "
                + roundupSubtitle(theme) + ".\n\nVéalas todas en " + settings.portalBaseUrl() + "\n\n" + settings.hashtags();
        return caption.length() > SocialPost.MAX_CAPTION ? caption.substring(0, SocialPost.MAX_CAPTION) : caption;
    }
}
