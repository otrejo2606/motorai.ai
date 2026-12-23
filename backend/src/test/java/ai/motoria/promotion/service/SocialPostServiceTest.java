package ai.motoria.promotion.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.port.ListingPromotionSnapshot;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.promotion.domain.SocialNetwork;
import ai.motoria.promotion.domain.SocialPost;
import ai.motoria.promotion.domain.SocialPostStatus;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.integration.SocialPublishException;
import ai.motoria.promotion.integration.SocialPublisher;
import ai.motoria.promotion.integration.SocialPublishers;
import ai.motoria.promotion.repository.SocialPostRepository;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-promocion-redes D3/D4: drafts per network, images only from selling angles, approval before publishing, a
 * refusal of the network is stored and a manual link must be https.
 */
class SocialPostServiceTest {

    private final SocialPostRepository repository = mock(SocialPostRepository.class);
    private final ListingPromotionPort listingPort = mock(ListingPromotionPort.class);
    private final MediaPort mediaPort = mock(MediaPort.class);
    private final SocialPublishers publishers = mock(SocialPublishers.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final UUID listingId = UUID.randomUUID();
    private final UUID reviewerId = UUID.randomUUID();
    private SocialPostService service;

    @BeforeEach
    void setUp() throws Exception {
        service = new SocialPostService();
        service.postRepository = repository;
        service.listingPort = listingPort;
        service.mediaPort = mediaPort;
        service.publishers = publishers;
        service.currentUser = currentUser;
        service.settings = PromotionFixtures.settings();
        when(currentUser.id()).thenReturn(reviewerId);
        when(publishers.nameFor(any())).thenReturn("manual");
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, UUID.randomUUID(), ListingStatus.PUBLISHED, null)));
        when(mediaPort.readPublicCopy(any(), eq("SOCIAL_POST"))).thenReturn(jpeg());
        when(mediaPort.publishPublicImage(anyString(), any())).thenAnswer(call -> "https://cdn/" + call.getArgument(0));
    }

    private static byte[] jpeg() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(64, 48, BufferedImage.TYPE_INT_RGB), "jpg", out);
        return out.toByteArray();
    }

    @Test
    void aPaidPlacementCreatesOneDraftPerNetworkOnce() {
        UUID promotionId = UUID.randomUUID();
        when(repository.existsForPromotion(promotionId, SocialNetwork.FACEBOOK)).thenReturn(true);

        service.createDraftsForPromotion(promotionId, listingPort.find(listingId).orElseThrow());

        ArgumentCaptor<SocialPost> captor = ArgumentCaptor.forClass(SocialPost.class);
        verify(repository, times(2)).persist(captor.capture());
        assertEquals(List.of(SocialNetwork.INSTAGRAM, SocialNetwork.TIKTOK),
                captor.getAllValues().stream().map(SocialPost::getNetwork).toList());
        assertTrue(captor.getAllValues().stream().allMatch(post -> post.getStatus() == SocialPostStatus.PENDING_RENDER));
        assertTrue(captor.getAllValues().get(0).getCaption().contains("https://motoriacr.com/listings/" + listingId));
    }

    @Test
    void onlySellingAnglesGoToSocialNetworks() {
        List<String> slots = SocialPostService.socialPhotos(listingPort.find(listingId).orElseThrow()).stream()
                .map(ListingPromotionSnapshot.Photo::slot).toList();
        assertEquals(List.of("FRONT_LEFT", "FRONT", "REAR", "INTERIOR_FRONT"), slots);
    }

    @Test
    void aBackofficePostIsRenderedRightAwayAsADraft() {
        PromotionViews.SocialPost view = service.create(listingId, SocialNetwork.INSTAGRAM);

        assertEquals(SocialPostStatus.DRAFT, view.status());
        assertEquals(5, view.imageUrls().size());
        verify(mediaPort, times(4)).readPublicCopy(any(), eq("SOCIAL_POST"));
        assertTrue(view.imageUrls().get(0).startsWith("https://cdn/social/" + view.id() + "/"));
    }

    @Test
    void aPostOfAnUnpublishedListingCannotBeCreated() {
        UUID sold = UUID.randomUUID();
        when(listingPort.find(sold)).thenReturn(Optional.of(
                PromotionFixtures.listing(sold, UUID.randomUUID(), ListingStatus.SOLD, null)));
        assertThrows(InvalidStateException.class, () -> service.create(sold, SocialNetwork.FACEBOOK));
        verify(repository, never()).persist(any(SocialPost.class));
    }

    @Test
    void aDraftCannotBePublishedWithoutApproval() {
        SocialPost post = stored(false);
        assertThrows(InvalidStateException.class, () -> service.publish(post.getId()));
    }

    @Test
    void aManualNetworkAsksForTheLink() {
        SocialPost post = stored(true);
        when(publishers.forNetwork(SocialNetwork.INSTAGRAM)).thenReturn(Optional.empty());
        assertThrows(BusinessRuleException.class, () -> service.publish(post.getId()));
        assertEquals(SocialPostStatus.APPROVED, post.getStatus());
    }

    @Test
    void anApprovedPostIsPublishedThroughTheApi() {
        SocialPost post = stored(true);
        SocialPublisher publisher = mock(SocialPublisher.class);
        when(publisher.name()).thenReturn("meta");
        when(publisher.publish(eq(SocialNetwork.INSTAGRAM), anyString(), anyList()))
                .thenReturn(new SocialPublisher.Result("178", "https://www.instagram.com/p/abc"));
        when(publishers.forNetwork(SocialNetwork.INSTAGRAM)).thenReturn(Optional.of(publisher));

        PromotionViews.SocialPost view = service.publish(post.getId());

        assertEquals(SocialPostStatus.PUBLISHED, view.status());
        assertEquals("https://www.instagram.com/p/abc", view.externalUrl());
        assertEquals("meta:" + reviewerId, post.getPublishedBy());
    }

    @Test
    void aRefusalOfTheNetworkIsStoredAndCanBeRetried() {
        SocialPost post = stored(true);
        SocialPublisher publisher = mock(SocialPublisher.class);
        when(publisher.publish(any(), anyString(), anyList())).thenThrow(new SocialPublishException("HTTP 400: bad"));
        when(publishers.forNetwork(SocialNetwork.INSTAGRAM)).thenReturn(Optional.of(publisher));

        PromotionViews.SocialPost view = service.publish(post.getId());

        assertEquals(SocialPostStatus.FAILED, view.status());
        assertEquals("HTTP 400: bad", view.error());
        assertTrue(post.canPublish());
    }

    @Test
    void aManualLinkMustBeHttps() {
        SocialPost post = stored(true);
        assertThrows(BusinessRuleException.class, () -> service.markPublished(post.getId(), "javascript:alert(1)"));
        assertThrows(BusinessRuleException.class, () -> service.markPublished(post.getId(), "http://facebook.com/x"));
        assertThrows(BusinessRuleException.class, () -> service.markPublished(post.getId(), "https://u:p@evil.test/"));
        assertFalse(post.getStatus() == SocialPostStatus.PUBLISHED);

        service.markPublished(post.getId(), "https://www.facebook.com/motoria/posts/1");
        assertEquals(SocialPostStatus.PUBLISHED, post.getStatus());
        assertEquals("manual:" + reviewerId, post.getPublishedBy());
    }

    @Test
    void theRenderJobMarksPostsOfUnpublishedListingsAsFailed() {
        UUID sold = UUID.randomUUID();
        when(listingPort.find(sold)).thenReturn(Optional.of(
                PromotionFixtures.listing(sold, UUID.randomUUID(), ListingStatus.SOLD, null)));
        SocialPost post = SocialPost.pendingRender(sold, UUID.randomUUID(), SocialNetwork.TIKTOK, "Hola");
        when(repository.findByIdOptional(post.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(Optional.of(post));

        service.renderPending(post.getId());

        assertEquals(SocialPostStatus.FAILED, post.getStatus());
        verify(mediaPort, never()).publishPublicImage(anyString(), any());
    }

    private SocialPost stored(boolean approved) {
        SocialPost post = SocialPost.pendingRender(listingId, null, SocialNetwork.INSTAGRAM, "Hola");
        post.rendered(List.of("https://cdn/a.jpg"));
        if (approved) {
            post.approve("someone", java.time.Instant.now());
        }
        when(repository.findByIdOptional(post.getId(), LockModeType.PESSIMISTIC_WRITE)).thenReturn(Optional.of(post));
        return post;
    }
}
