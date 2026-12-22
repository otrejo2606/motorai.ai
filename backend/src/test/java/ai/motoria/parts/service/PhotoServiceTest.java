package ai.motoria.parts.service;

import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.file.TestImages;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
