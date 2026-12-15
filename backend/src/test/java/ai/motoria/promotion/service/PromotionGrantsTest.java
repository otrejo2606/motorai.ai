package ai.motoria.promotion.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.promotion.domain.ListingPromotion;
import ai.motoria.promotion.domain.PromotionCredit;
import ai.motoria.promotion.domain.PromotionSource;
import ai.motoria.promotion.repository.ListingPromotionRepository;
import ai.motoria.promotion.repository.PromotionCreditRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-captacion-mercado D7/D8: free placements and the referral reward. */
class PromotionGrantsTest {

    PromotionGrants grants;
    UUID listingId = UUID.randomUUID();
    UUID sellerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        grants = new PromotionGrants();
        grants.promotionRepository = mock(ListingPromotionRepository.class);
        grants.creditRepository = mock(PromotionCreditRepository.class);
        grants.listingPort = mock(ListingPromotionPort.class);
        grants.socialPostService = mock(SocialPostService.class);
        grants.notificationPort = mock(NotificationPort.class);
        grants.settings = PromotionFixtures.settings();
        grants.socialSources = List.of("PAID", "CERTIFICATION");
        grants.maxReferralRewardsPerMonth = 5;
        grants.referralRewardDays = 7;
        grants.creditValidity = Duration.ofDays(180);
    }

    @Test
    void theWelcomeGiftStartsAfterTheCurrentPlacementAndMakesNoSocialPost() {
        Instant current = Instant.now().plus(Duration.ofDays(3));
        when(grants.listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, sellerId, ListingStatus.PUBLISHED, current)));

        ListingPromotion promotion = grants.grant(listingId, 7, PromotionSource.WELCOME).orElseThrow();

        assertEquals(current, promotion.getStartsAt());
        verify(grants.listingPort).featureUntil(listingId, current.plus(Duration.ofDays(7)));
        verify(grants.socialPostService, never()).createDraftsForPromotion(any(), any());
        verify(grants.notificationPort).notify(eq(sellerId), eq(NotificationType.FEATURED_GRANTED), anyString(),
                anyString(), eq("/listings/" + listingId));
    }

    @Test
    void theCertificationPlacementIsGivenOnceAndGetsSocialDrafts() {
        when(grants.listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, sellerId, ListingStatus.PUBLISHED, null)));
        assertTrue(grants.grant(listingId, 7, PromotionSource.CERTIFICATION).isPresent());
        verify(grants.socialPostService).createDraftsForPromotion(any(), any());

        when(grants.promotionRepository.existsForSource(listingId, PromotionSource.CERTIFICATION)).thenReturn(true);
        assertTrue(grants.grant(listingId, 7, PromotionSource.CERTIFICATION).isEmpty());
    }

    @Test
    void nothingIsGivenToAListingThatIsNotPublished() {
        when(grants.listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, sellerId, ListingStatus.PAUSED, null)));
        assertTrue(grants.grant(listingId, 7, PromotionSource.WELCOME).isEmpty());
        verify(grants.listingPort, never()).featureUntil(any(), any());
    }

    @Test
    void theReferrerEarnsOneCreditPerInvitedPersonWithinTheMonthlyLimit() {
        UUID referrer = UUID.randomUUID();
        UUID invited = UUID.randomUUID();
        PromotionCredit credit = grants.rewardReferral(referrer, invited).orElseThrow();
        ArgumentCaptor<PromotionCredit> stored = ArgumentCaptor.forClass(PromotionCredit.class);
        verify(grants.creditRepository).persist(stored.capture());
        assertEquals(referrer, stored.getValue().getUserId());
        assertEquals(7, credit.getDays());
        verify(grants.notificationPort).notify(eq(referrer), eq(NotificationType.REFERRAL_REWARD), anyString(),
                anyString(), eq("/referrals"));

        when(grants.creditRepository.existsForReference(PromotionSource.REFERRAL, invited)).thenReturn(true);
        assertTrue(grants.rewardReferral(referrer, invited).isEmpty());

        UUID another = UUID.randomUUID();
        when(grants.creditRepository.countSince(eq(referrer), eq(PromotionSource.REFERRAL), any())).thenReturn(5L);
        assertTrue(grants.rewardReferral(referrer, another).isEmpty());
        assertTrue(grants.rewardReferral(invited, invited).isEmpty());
    }
}
