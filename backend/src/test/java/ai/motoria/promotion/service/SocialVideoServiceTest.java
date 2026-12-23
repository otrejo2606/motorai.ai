package ai.motoria.promotion.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.ForbiddenOperationException;
import ai.motoria.common.exception.InvalidStateException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.ListingPromotionPort;
import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.port.MediaPort;
import ai.motoria.common.port.MediaReadUrl;
import ai.motoria.promotion.domain.SocialVideo;
import ai.motoria.promotion.domain.SocialVideoAvatar;
import ai.motoria.promotion.domain.SocialVideoKind;
import ai.motoria.promotion.domain.SocialVideoStatus;
import ai.motoria.promotion.domain.SocialVideoVoice;
import ai.motoria.promotion.domain.VideoSpec;
import ai.motoria.promotion.dto.VideoRequests;
import ai.motoria.promotion.dto.VideoViews;
import ai.motoria.promotion.repository.SocialVideoRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-videos-redes: script from the listing, recordings per scene, the voice never says other text than the script,
 * the worker queue and what the worker may read.
 */
class SocialVideoServiceTest {

    private final SocialVideoRepository repository = mock(SocialVideoRepository.class);
    private final ListingPromotionPort listingPort = mock(ListingPromotionPort.class);
    private final MediaPort mediaPort = mock(MediaPort.class);
    private final UUID listingId = UUID.randomUUID();
    private final Instant now = Instant.parse("2026-12-15T18:00:00Z");
    private SocialVideoService service;
    private SocialVideo stored;

    @BeforeEach
    void setUp() {
        service = new SocialVideoService();
        service.repository = repository;
        service.listingPort = listingPort;
        service.mediaPort = mediaPort;
        service.objectMapper = new ObjectMapper().findAndRegisterModules();
        service.siteLabel = "motoriacr.com";
        service.clock = Clock.fixed(now, ZoneOffset.UTC);
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, UUID.randomUUID(), ListingStatus.PUBLISHED, null)));
        doAnswer(call -> {
            stored = call.getArgument(0);
            return null;
        }).when(repository).persist(any(SocialVideo.class));
        when(repository.findByIdOptional(any(UUID.class))).thenAnswer(call -> Optional.ofNullable(stored));
        when(repository.findByIdOptional(any(UUID.class), eq(LockModeType.PESSIMISTIC_WRITE)))
                .thenAnswer(call -> Optional.ofNullable(stored));
        when(mediaPort.generatedFileReadUrl(anyString()))
                .thenAnswer(call -> new MediaReadUrl(null, "https://s3/" + call.getArgument(0), now.plusSeconds(300)));
    }

    private VideoViews.SocialVideo listingVideo(SocialVideoVoice voice) {
        return service.create(new VideoRequests.Create(SocialVideoKind.LISTING, listingId, SocialVideoAvatar.FOUNDER, voice));
    }

    private static byte[] audio() {
        return new byte[4096];
    }

    @Test
    void listingScriptUsesTheListingAndAFrontPhoto() {
        VideoViews.SocialVideo video = listingVideo(SocialVideoVoice.RECORDED);

        assertEquals(SocialVideoStatus.DRAFT, video.status());
        assertEquals(4, video.scenes().size());
        assertEquals("Toyota Corolla 2021, en San José, por 11,5 millones de colones. Certificado Motoria.", video.scenes().get(1).say());
        assertTrue(video.scenes().stream().noneMatch(VideoViews.Scene::recorded));
        assertTrue(video.posts().keySet().containsAll(List.of("TIKTOK", "INSTAGRAM", "FACEBOOK", "YOUTUBE")));
        assertTrue(video.posts().get("YOUTUBE").contains("#Shorts"));
        VideoSpec spec = service.read(stored.getSpec());
        assertNotNull(spec.scenes().get(1).photoMediaId());
        assertEquals("motoriacr.com", spec.scenes().get(3).url());
    }

    @Test
    void listingVideoNeedsAPublishedListing() {
        when(listingPort.find(listingId)).thenReturn(Optional.of(
                PromotionFixtures.listing(listingId, UUID.randomUUID(), ListingStatus.DRAFT, null)));
        assertThrows(InvalidStateException.class, () -> listingVideo(SocialVideoVoice.RECORDED));
        assertThrows(BusinessRuleException.class, () -> service.create(new VideoRequests.Create(SocialVideoKind.LISTING, null,
                SocialVideoAvatar.MORA, SocialVideoVoice.SYNTHETIC)));
    }

    @Test
    void tipsVideoHasNoListing() {
        VideoViews.SocialVideo video = service.create(new VideoRequests.Create(SocialVideoKind.TIPS, listingId,
                SocialVideoAvatar.MORA, SocialVideoVoice.SYNTHETIC));
        assertNull(video.listingId());
        assertEquals(3, video.scenes().size());
    }

    @Test
    void recordedVideoRendersOnlyWhenEverySceneIsRecorded() {
        UUID id = listingVideo(SocialVideoVoice.RECORDED).id();
        assertThrows(BusinessRuleException.class, () -> service.render(id));

        for (int i = 0; i < 4; i++) {
            service.record(id, i, "audio/webm;codecs=opus", audio());
        }
        verify(mediaPort, org.mockito.Mockito.times(4))
                .storeGeneratedFile(startsWith("generated/social-videos/" + id + "/voz-"), any(), eq("audio/webm"));
        assertEquals(SocialVideoStatus.QUEUED, service.render(id).status());
    }

    @Test
    void changingTheTextDropsTheRecordingOfThatScene() {
        UUID id = listingVideo(SocialVideoVoice.RECORDED).id();
        service.record(id, 0, "audio/webm", audio());
        String key = stored.audioKeyList().get(0);

        VideoViews.SocialVideo edited = service.editScene(id, 0, new VideoRequests.EditScene("Hola, soy Omar.", "Hola."));

        assertEquals("Hola, soy Omar.", edited.scenes().get(0).say());
        assertFalse(edited.scenes().get(0).recorded());
        verify(mediaPort).deleteGeneratedFile(key);
    }

    @Test
    void reRecordingReplacesTheOldFile() {
        UUID id = listingVideo(SocialVideoVoice.RECORDED).id();
        service.record(id, 2, "audio/webm", audio());
        String first = stored.audioKeyList().get(2);
        service.record(id, 2, "audio/ogg", audio());
        verify(mediaPort).deleteGeneratedFile(first);
        assertTrue(stored.audioKeyList().get(2).endsWith(".ogg"));
    }

    @Test
    void rejectsWhatIsNotAudio() {
        UUID id = listingVideo(SocialVideoVoice.RECORDED).id();
        assertThrows(BusinessRuleException.class, () -> service.record(id, 0, "text/html", audio()));
        assertThrows(BusinessRuleException.class, () -> service.record(id, 0, "audio/webm", new byte[10]));
        assertThrows(NotFoundException.class, () -> service.record(id, 9, "audio/webm", audio()));
        verify(mediaPort, never()).storeGeneratedFile(anyString(), any(), anyString());
    }

    @Test
    void syntheticVoiceCannotTakeRecordings() {
        UUID id = listingVideo(SocialVideoVoice.SYNTHETIC).id();
        assertThrows(InvalidStateException.class, () -> service.record(id, 0, "audio/webm", audio()));
        assertEquals(SocialVideoStatus.QUEUED, service.render(id).status());
    }

    @Test
    void workerTakesTheVideoUploadsAndFinishes() {
        UUID id = listingVideo(SocialVideoVoice.SYNTHETIC).id();
        service.render(id);
        when(repository.nextQueued()).thenAnswer(call -> stored.getStatus() == SocialVideoStatus.QUEUED
                ? Optional.of(stored) : Optional.empty());
        when(repository.rendering()).thenReturn(List.of());

        VideoViews.WorkerJob job = service.claim().orElseThrow();
        assertEquals(id, job.id());
        assertEquals(4, job.spec().scenes().size());
        assertEquals(SocialVideoStatus.RENDERING, stored.getStatus());
        assertTrue(service.claim().isEmpty());

        byte[] mp4 = new byte[200];
        mp4[4] = 'f';
        mp4[5] = 't';
        mp4[6] = 'y';
        mp4[7] = 'p';
        byte[] jpeg = new byte[200];
        jpeg[0] = (byte) 0xff;
        jpeg[1] = (byte) 0xd8;
        service.workerUpload(id, "video", mp4);
        service.workerUpload(id, "cover", jpeg);
        assertThrows(BusinessRuleException.class, () -> service.workerUpload(id, "video", jpeg));
        service.workerRendered(id, new VideoRequests.Rendered(21000, List.of(3.8, 6.9, 10.8, 6.7)));

        assertEquals(SocialVideoStatus.READY, stored.getStatus());
        assertEquals("generated/social-videos/" + id + "/" + now.toEpochMilli() + "-video.mp4", stored.getVideoKey());
        assertTrue(service.videoUrl(id).url().contains("-video.mp4"));
        assertThrows(InvalidStateException.class, () -> service.workerUpload(id, "video", mp4));
    }

    /** Renders a synthetic-voice listing video to READY with a known timeline. */
    private UUID renderedVideo() {
        UUID id = listingVideo(SocialVideoVoice.SYNTHETIC).id();
        service.render(id);
        stored.claim(now);
        stored.rendered("generated/social-videos/" + id + "/1-video.mp4", "generated/social-videos/" + id + "/1-portada.jpg",
                28200, List.of(3.8, 6.9, 10.8, 6.7), now);
        return id;
    }

    @Test
    void voiceOverNeedsARenderedVideoAndQueuesItWithTheSameTimeline() {
        UUID draft = listingVideo(SocialVideoVoice.SYNTHETIC).id();
        assertThrows(InvalidStateException.class, () -> service.overdub(draft, "audio/webm", audio()));

        UUID id = renderedVideo();
        VideoViews.SocialVideo view = service.overdub(id, "audio/webm;codecs=opus", audio());
        assertTrue(view.overdubbed());
        assertEquals(SocialVideoStatus.QUEUED, view.status());
        assertEquals(List.of(3.8, 6.9, 10.8, 6.7), view.timeline());
        verify(mediaPort).storeGeneratedFile(startsWith("generated/social-videos/" + id + "/encima-"), any(), eq("audio/webm"));

        when(repository.nextQueued()).thenReturn(Optional.of(stored));
        when(repository.rendering()).thenReturn(List.of());
        VideoViews.WorkerJob job = service.claim().orElseThrow();
        assertTrue(job.overdub());
        assertEquals(List.of(3.8, 6.9, 10.8, 6.7), job.timeline());
        when(mediaPort.readGeneratedFile(eq(stored.getOverdubKey()), any(Long.class))).thenReturn(new byte[]{7});
        assertArrayEquals(new byte[]{7}, service.workerOverdub(id));
    }

    @Test
    void recordedVoiceWithAVoiceOverNeedsNoSceneRecordings() {
        UUID id = listingVideo(SocialVideoVoice.RECORDED).id();
        for (int i = 0; i < 4; i++) {
            service.record(id, i, "audio/webm", audio());
        }
        service.render(id);
        stored.claim(now);
        stored.rendered("v.mp4", "c.jpg", 20000, List.of(3.0, 5.0, 7.0, 5.0), now);
        service.overdub(id, "audio/ogg", audio());
        assertTrue(stored.missingRecordings().isEmpty());
        assertEquals(SocialVideoStatus.QUEUED, stored.getStatus());
    }

    @Test
    void changingTheTextOrRemovingDropsTheVoiceOver() {
        UUID id = renderedVideo();
        service.overdub(id, "audio/webm", audio());
        stored.claim(now);
        stored.rendered("v2.mp4", "c2.jpg", 28200, List.of(3.8, 6.9, 10.8, 6.7), now);
        String key = stored.getOverdubKey();
        assertNotNull(key);

        VideoViews.Scene first = service.get(id).scenes().get(0);
        VideoViews.SocialVideo edited = service.editScene(id, 0, new VideoRequests.EditScene(first.say() + " Pura vida.", first.caption()));
        assertFalse(edited.overdubbed());
        verify(mediaPort).deleteGeneratedFile(key);
        // The timeline of the last video is kept: a new voice-over can be recorded after rendering again.
        assertTrue(edited.canOverdub());

        service.overdub(id, "audio/webm", audio());
        stored.claim(now);
        stored.rendered("v3.mp4", "c3.jpg", 28200, List.of(3.8, 6.9, 10.8, 6.7), now);
        assertFalse(service.removeOverdub(id).overdubbed());
        assertEquals(SocialVideoStatus.DRAFT, stored.getStatus());
    }

    @Test
    void voiceOverMustBeAudioOfAtMostTenMegabytes() {
        UUID id = renderedVideo();
        assertThrows(BusinessRuleException.class, () -> service.overdub(id, "video/mp4", audio()));
        assertThrows(BusinessRuleException.class,
                () -> service.overdub(id, "audio/webm", new byte[(int) SocialVideoService.MAX_OVERDUB_BYTES + 1]));
    }

    @Test
    void workerReadsOnlyThePhotoOfItsScript() {
        UUID id = listingVideo(SocialVideoVoice.SYNTHETIC).id();
        assertThrows(InvalidStateException.class, () -> service.workerPhoto(id, 1));
        service.render(id);
        stored.claim(now);
        UUID photo = service.read(stored.getSpec()).scenes().get(1).photoMediaId();
        when(mediaPort.readPublicCopy(photo, "SOCIAL_VIDEO")).thenReturn(new byte[]{1});

        assertArrayEquals(new byte[]{1}, service.workerPhoto(id, 1));
        assertThrows(NotFoundException.class, () -> service.workerPhoto(id, 0));
    }

    @Test
    void silentWorkerGivesTheVideoBackThenFails() {
        SocialVideo video = SocialVideo.draft(SocialVideoKind.TIPS, null, SocialVideoAvatar.MORA,
                SocialVideoVoice.SYNTHETIC, "{}", 3);
        for (int attempt = 1; attempt <= SocialVideo.MAX_ATTEMPTS; attempt++) {
            if (attempt == 1) {
                video.queue();
            }
            video.claim(now);
            assertFalse(video.releaseIfStale(now.plus(Duration.ofMinutes(5)), Duration.ofMinutes(15)));
            assertTrue(video.releaseIfStale(now.plus(Duration.ofMinutes(16)), Duration.ofMinutes(15)));
        }
        assertEquals(SocialVideoStatus.FAILED, video.getStatus());
    }

    @Test
    void spokenPrices() {
        assertEquals("23,9 millones de colones", SocialVideoScripts.spokenPrice(new BigDecimal("23900000"), "CRC"));
        assertEquals("18 500 dólares", SocialVideoScripts.spokenPrice(new BigDecimal("18500"), "USD"));
        assertEquals("12 millones de colones", SocialVideoScripts.spokenPrice(new BigDecimal("12000000"), "CRC"));
    }

    @Test
    void workerTokenIsCheckedInConstantTimeAndRequiresASecret() {
        VideoWorkerAuth auth = new VideoWorkerAuth();
        auth.secret = Optional.empty();
        auth.init();
        assertThrows(ForbiddenOperationException.class, () -> auth.check("anything"));

        auth.secret = Optional.of("x".repeat(40));
        auth.init();
        auth.check("x".repeat(40));
        assertThrows(ForbiddenOperationException.class, () -> auth.check("y".repeat(40)));
        assertThrows(ForbiddenOperationException.class, () -> auth.check(null));
    }
}
