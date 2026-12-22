package ai.motoria.media.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.file.TestImages;
import ai.motoria.media.domain.MediaKind;
import ai.motoria.media.domain.MediaObject;
import ai.motoria.media.exception.MediaErrorCodes;
import ai.motoria.media.integration.ObjectStoragePort;
import ai.motoria.media.repository.MediaObjectRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Audit M1: the stored original of a listing photo is measured on its header before the angle check decodes it. */
class PhotoAngleImageReaderTest {

    private final MediaObjectRepository repository = mock(MediaObjectRepository.class);
    private final ObjectStoragePort storage = mock(ObjectStoragePort.class);
    private final MediaAccessService accessService = mock(MediaAccessService.class);
    private final PhotoAngleImageReader reader = new PhotoAngleImageReader();
    private MediaObject media;

    @BeforeEach
    void setUp() {
        MediaPolicy policy = new MediaPolicy();
        policy.maxListingPhoto = 5 * 1024 * 1024;
        reader.mediaObjectRepository = repository;
        reader.objectStorage = storage;
        reader.mediaPolicy = policy;
        reader.mediaAccessService = accessService;
        reader.imageSanitizer = new ImageSanitizer();
        media = MediaObject.pendingUpload(UUID.randomUUID(), UUID.randomUUID(), MediaKind.LISTING_PHOTO, "FRONT",
                "confirmed/listing_photo/x", "image/png", 100);
        media.confirm(100, "0".repeat(64), 1280, 960, null, Instant.now());
        when(repository.findByIdOptional(media.getId())).thenReturn(Optional.of(media));
    }

    @Test
    void replacedOriginalWithABombIsRefusedBeforeDecoding() {
        when(storage.read(eq(media.getStorageKey()), anyLong())).thenReturn(TestImages.pngBomb(60_000, 60_000));

        BusinessRuleException refused = assertThrows(BusinessRuleException.class, () -> reader.read(media.getId()));

        assertEquals(MediaErrorCodes.MEDIA_IMAGE_TOO_LARGE, refused.getCode());
        verifyNoInteractions(accessService);
    }

    @Test
    void normalPhotoIsReadAndLogged() {
        byte[] png = TestImages.encoded(1280, 960, "png");
        when(storage.read(eq(media.getStorageKey()), anyLong())).thenReturn(png);

        assertEquals(png, reader.read(media.getId()).content());
        verify(accessService).logAccess(media.getId(), PhotoAngleImageReader.PURPOSE);
    }
}
