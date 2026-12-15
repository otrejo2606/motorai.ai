package ai.motoria.promotion.service;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.port.PromotionCreditPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.domain.PromotionCredit;
import ai.motoria.promotion.domain.PromotionSource;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.exception.PromotionErrorCodes;
import ai.motoria.promotion.repository.ListingPromotionRepository;
import ai.motoria.promotion.repository.PromotionCreditRepository;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Featured placements Motoria gives (add-captacion-mercado D7/D8): the welcome gift on the first listing, the
 * placement included with a partner certificate and the referral credits. They run like a paid one (after the current
 * placement, if any); social drafts are created only for the sources in {@code motoria.promotion.social.sources}.
 */
@ApplicationScoped
public class PromotionGrants implements PromotionCreditPort {

    @Inject
    ListingPromotionRepository promotionRepository;

    @Inject
    PromotionCreditRepository creditRepository;

    @Inject
    ListingPromotionPort listingPort;

    @Inject
    SocialPostService socialPostService;

    @Inject
    NotificationPort notificationPort;

    @Inject
    PromotionSettings settings;

    @Inject
    CurrentUser currentUser;

    @ConfigProperty(name = "motoria.promotion.social.sources", defaultValue = "PAID,CERTIFICATION")
    List<String> socialSources;

    @ConfigProperty(name = "motoria.referral.max-rewards-per-month", defaultValue = "5")
    int maxReferralRewardsPerMonth;

    @ConfigProperty(name = "motoria.referral.reward-days", defaultValue = "7")
    int referralRewardDays;

    @ConfigProperty(name = "motoria.referral.credit-validity", defaultValue = "P180D")
    Duration creditValidity;

    /**
     * Grants a free placement to a published listing in the caller's transaction.
     *
     * @return the placement, or empty when the listing is not published or already got this kind of gift
     */
    public Optional<ListingPromotion> grant(UUID listingId, int days, PromotionSource source) {
        Optional<ListingPromotionSnapshot> found = listingPort.find(listingId);
        if (found.isEmpty() || !found.get().isPublished()) {
            return Optional.empty();
        }
        if ((source == PromotionSource.WELCOME || source == PromotionSource.CERTIFICATION)
                && promotionRepository.existsForSource(listingId, source)) {
            return Optional.empty();
        }
        ListingPromotionSnapshot listing = found.get();
        Instant now = Instant.now();
        Instant from = listing.featuredUntil() != null && listing.featuredUntil().isAfter(now)
                ? listing.featuredUntil() : now;
        ListingPromotion promotion = ListingPromotion.granted(listingId, listing.sellerId(), days, source,
                settings.currency(), from);
        promotionRepository.persist(promotion);
        listingPort.featureUntil(listingId, promotion.getEndsAt());
        if (socialSources().contains(source)) {
            socialPostService.createDraftsForPromotion(promotion.getId(), listing);
        }
        notificationPort.notify(listing.sellerId(), NotificationType.FEATURED_GRANTED,
                "Su anuncio está destacado " + days + " días",
                switch (source) {
                    case WELCOME -> "Regalo de bienvenida: su primer anuncio sale en la franja de destacados.";
                    case CERTIFICATION -> "Incluido con la certificación del taller aliado.";
                    case REFERRAL -> "Usó un crédito por invitar a otra persona.";
                    case PAID -> "";
                },
                "/listings/" + listingId);
        Log.infov("promotion.granted source={0} listing={1} until={2}", source, listingId, promotion.getEndsAt());
        return Optional.of(promotion);
    }

    /** The invited person published their first listing: the person who invited them earns a credit (D7). */
    public Optional<PromotionCredit> rewardReferral(UUID referrerId, UUID invitedUserId) {
        if (referrerId == null || referrerId.equals(invitedUserId)
                || creditRepository.existsForReference(PromotionSource.REFERRAL, invitedUserId)) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        Instant monthStart = now.atZone(java.time.ZoneId.of("America/Costa_Rica")).withDayOfMonth(1)
                .toLocalDate().atStartOfDay(java.time.ZoneId.of("America/Costa_Rica")).toInstant();
        if (creditRepository.countSince(referrerId, PromotionSource.REFERRAL, monthStart) >= maxReferralRewardsPerMonth) {
            Log.infov("promotion.referral.monthly-limit referrer={0}", referrerId);
            return Optional.empty();
        }
        PromotionCredit credit = PromotionCredit.issue(referrerId, referralRewardDays, PromotionSource.REFERRAL,
                invitedUserId, now.plus(creditValidity));
        creditRepository.persist(credit);
        notificationPort.notify(referrerId, NotificationType.REFERRAL_REWARD,
                "Ganó " + referralRewardDays + " días de destacado",
                "Una persona que usted invitó publicó su primer anuncio. Use el crédito en cualquiera de sus anuncios "
                        + "publicados.",
                "/referrals");
        return Optional.of(credit);
    }

    @Transactional
    public List<PromotionViews.Credit> myCredits() {
        Instant now = Instant.now();
        return creditRepository.forUser(currentUser.id()).stream()
                .map(credit -> new PromotionViews.Credit(credit.getId(), credit.getDays(), credit.getSource(),
                        credit.statusAt(now).name(), credit.getExpiresAt(), credit.getCreatedAt()))
                .toList();
    }

    @Audited
    @Transactional
    public PromotionViews.Promotion redeem(UUID listingId, UUID creditId) {
        UUID userId = currentUser.id();
        ListingPromotionSnapshot listing = listingPort.find(listingId)
                .orElseThrow(() -> new NotFoundException(PromotionErrorCodes.LISTING_NOT_FOUND, "Listing not found"));
        if (!listing.sellerId().equals(userId)) {
            throw new ForbiddenOperationException(PromotionErrorCodes.NOT_LISTING_OWNER, "The listing is not yours");
        }
        if (!listing.isPublished()) {
            throw new InvalidStateException(PromotionErrorCodes.PROMOTION_LISTING_NOT_PUBLISHED,
                    "Only a published listing can be featured");
        }
        PromotionCredit credit = creditRepository.findByIdOptional(creditId)
                .filter(found -> found.getUserId().equals(userId))
                .orElseThrow(() -> new BusinessRuleException(PromotionErrorCodes.PROMOTION_CREDIT_NOT_AVAILABLE,
                        "The credit is not available"));
        Instant now = Instant.now();
        if (credit.statusAt(now) != PromotionCredit.Status.AVAILABLE) {
            throw new BusinessRuleException(PromotionErrorCodes.PROMOTION_CREDIT_NOT_AVAILABLE,
                    "The credit is not available");
        }
        ListingPromotion promotion = grant(listingId, credit.getDays(), credit.getSource())
                .orElseThrow(() -> new BusinessRuleException(PromotionErrorCodes.PROMOTION_CREDIT_NOT_AVAILABLE,
                        "The credit cannot be used on this listing"));
        credit.use(promotion.getId(), now);
        return PromotionService.toView(promotion, null);
    }

    @Override
    @Transactional
    public long referralRewards(UUID userId) {
        return creditRepository.countBySource(userId, PromotionSource.REFERRAL);
    }

    private Set<PromotionSource> socialSources() {
        return socialSources.stream().map(String::trim).filter(value -> !value.isEmpty())
                .map(value -> {
                    try {
                        return PromotionSource.valueOf(value);
                    } catch (IllegalArgumentException exception) {
                        return null;
                    }
                })
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
    }
}
