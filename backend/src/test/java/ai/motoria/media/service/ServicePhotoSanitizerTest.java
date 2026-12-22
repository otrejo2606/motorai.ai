package ai.motoria.media.service;

import ai.motoria.media.domain.MediaKind;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.integration.ObjectStoragePort;
import ai.motoria.media.repository.MediaObjectRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Security audit S2: quote-request photos stored before the fix are re-encoded in place, without EXIF/GPS.
 */
class ServicePhotoSanitizerTest {

    private final MediaObjectRepository repository = mock(MediaObjectRepository.class);
    private final ObjectStoragePort objectStorage = mock(ObjectStoragePort.class);
    private final MediaAccessService accessService = mock(MediaAccessService.class);
    private ServicePhotoSanitizer sanitizer;

    @BeforeEach
    void setUp() {
        MediaPolicy policy = new MediaPolicy();
        policy.maxListingPhoto = 5 * 1024 * 1024;
        sanitizer = new ServicePhotoSanitizer();
        sanitizer.mediaObjectRepository = repository;
        sanitizer.objectStorage = objectStorage;
        sanitizer.imageSanitizer = new ImageSanitizer();
        sanitizer.mediaPolicy = policy;
        sanitizer.mediaAccessService = accessService;
        sanitizer.objectMapper = new ObjectMapper();
    }

    @Test
    void storedOriginalIsReplacedByACopyWithoutMetadataUnderTheSameKey() throws IOException {
        byte[] original = TestImages.jpegWithGps(800, 600);
        MediaObject media = confirmed(original, "{\"exif\":true,\"gps\":true,\"orientation\":1}");
        String key = media.getStorageKey();
        when(repository.listNotSanitized(MediaKind.SERVICE_PHOTO, 50)).thenReturn(List.of(media));
        when(objectStorage.read(eq(key), anyLong())).thenReturn(original);

        ServicePhotoSanitizer.Result result = sanitizer.sanitizePending(50);

        ArgumentCaptor<byte[]> stored = ArgumentCaptor.forClass(byte[].class);
        verify(objectStorage).putPrivate(eq(key), stored.capture(), eq("image/jpeg"));
        assertFalse(ExifReader.read(stored.getValue()).present());
        assertFalse(TestImages.containsExifMarker(stored.getValue()));
        assertEquals(1, result.sanitized());
        assertEquals(0, result.failed());
        assertEquals(key, media.getStorageKey());
        assertEquals(MediaUploadService.sha256(stored.getValue()), media.getSha256());
        assertEquals((long) stored.getValue().length, media.getSizeBytes());
        assertTrue(media.getCaptureMetadata().contains("\"sanitized\":true"));
        verify(accessService).logAccess(media.getId(), ServicePhotoSanitizer.READ_PURPOSE);
    }

    @Test
    void aPhotoThatCannotBeReadIsMarkedAndDoesNotStopTheBatch() throws IOException {
        byte[] original = TestImages.jpegWithGps(800, 600);
        MediaObject broken = confirmed(original, "{\"exif\":true,\"gps\":true,\"orientation\":1}");
        MediaObject fine = confirmed(original, null);
        when(repository.listNotSanitized(MediaKind.SERVICE_PHOTO, 2)).thenReturn(List.of(broken, fine));
        when(objectStorage.read(eq(broken.getStorageKey()), anyLong())).thenThrow(new IllegalStateException("gone"));
        when(objectStorage.read(eq(fine.getStorageKey()), anyLong())).thenReturn(original);
        when(repository.countNotSanitized(MediaKind.SERVICE_PHOTO)).thenReturn(1L);

        ServicePhotoSanitizer.Result result = sanitizer.sanitizePending(2);

        assertEquals(1, result.sanitized());
        assertEquals(1, result.failed());
        assertEquals(1L, result.remaining());
        assertTrue(broken.getCaptureMetadata().contains("\"sanitizeFailed\":true"));
        assertTrue(broken.getCaptureMetadata().contains("\"gps\":true"));
        assertFalse(broken.getCaptureMetadata().contains("\"sanitized\":true"));
        verify(objectStorage, never()).putPrivate(eq(broken.getStorageKey()), any(), anyString());
        assertTrue(fine.getCaptureMetadata().contains("\"sanitized\":true"));
    }

    @Test
    void nothingPendingChangesNothingAndTheBatchIsBounded() {
        when(repository.listNotSanitized(MediaKind.SERVICE_PHOTO, ServicePhotoSanitizer.MAX_BATCH)).thenReturn(List.of());

        ServicePhotoSanitizer.Result result = sanitizer.sanitizePending(100_000);

        assertEquals(0, result.sanitized());
        verify(repository).listNotSanitized(MediaKind.SERVICE_PHOTO, ServicePhotoSanitizer.MAX_BATCH);
        verify(objectStorage, never()).putPrivate(anyString(), any(), anyString());
    }

    private MediaObject confirmed(byte[] content, String captureMetadata) {
        MediaObject media = MediaObject.pendingUpload(UUID.randomUUID(), UUID.randomUUID(), MediaKind.SERVICE_PHOTO,
                null, "confirmed/service_photo/" + UUID.randomUUID(), "image/jpeg", content.length);
        media.confirm(content.length, MediaUploadService.sha256(content), 800, 600, captureMetadata, Instant.now());
        return media;
    }
}
