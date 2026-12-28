package ai.motoria.parts.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.file.TestImages;
import ai.motoria.common.port.MediaPort;
import ai.motoria.parts.exception.PartsErrorCodes;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Audit M2: product photos are measured on the header and decoded subsampled close to the published size. */
class PhotoServiceTest {

    @Test
    void bombIsRefusedOnTheHeader() {
        assertThrows(InvalidRequestException.class, () -> PhotoService.reencode(TestImages.pngBomb(9000, 9000)));
        assertThrows(InvalidRequestException.class, () -> PhotoService.reencode(TestImages.pngBomb(100, 300)));
    }

    @Test
    void largePhotoIsPublishedAtTheMaximumSide() throws IOException {
        byte[] jpeg = PhotoService.reencode(TestImages.encoded(4000, 3000, "png"));
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
        assertEquals(PhotoService.MAX_SIDE, image.getWidth());
        assertEquals(1200, image.getHeight());
    }

    /** Audit B4: an offer shows only the store's own uploaded photos. */
    @Test
    void offerPhotosMustBeTheStoresOwnUploads() {
        PhotoService service = new PhotoService();
        service.mediaPort = mock(MediaPort.class);
        when(service.mediaPort.publicFileUrl(anyString()))
                .thenAnswer(call -> "https://cdn.motoria.example/public/" + call.getArgument(0));
        UUID store = UUID.randomUUID();
        String own = "https://cdn.motoria.example/public/parts/products/" + store + "/0123456789abcdef.jpg";

        assertEquals(List.of(own, own.replace("0123", "aaaa")), service.ownedPhotos(store,
                List.of(own, "parts/products/" + store + "/aaaa456789abcdef.jpg", " ")));
        for (String foreign : List.of("https://evil.example/x.jpg", "http://tracker.example/p.gif",
                "/media/x.jpg", "https://cdn.motoria.example/public/parts/products/" + UUID.randomUUID()
                        + "/0123456789abcdef.jpg", own + "?x=1", own.replace(".jpg", ".svg"),
                "https://cdn.motoria.example/public/parts/products/" + store + "/../../logo.svg",
                "https://cdn.motoria.example.evil.example/public/parts/products/" + store + "/0123456789abcdef.jpg")) {
            InvalidRequestException refused = assertThrows(InvalidRequestException.class,
                    () -> service.ownedPhotos(store, List.of(foreign)), foreign);
            assertEquals(PartsErrorCodes.PARTS_OFFER_INVALID, refused.getCode());
        }
    }
}
