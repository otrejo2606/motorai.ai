package ai.motoria.ai.integration;

import ai.motoria.common.file.SafeImages;
import ai.motoria.common.file.TestImages;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Audit M1: the stored original is measured on its header before it is decoded for the vision model. */
class VisionImageEncoderTest {

    @Test
    void bombIsRefusedBeforeDecoding() {
        UncheckedIOException refused = assertThrows(UncheckedIOException.class,
                () -> new VisionImageEncoder().toJpegBase64(TestImages.pngBomb(40_000, 40_000), 1024));
        assertInstanceOf(SafeImages.TooLarge.class, refused.getCause());
    }

    @Test
    void photoIsReducedToTheMaximumSide() throws IOException {
        String jpeg = new VisionImageEncoder().toJpegBase64(TestImages.encoded(3000, 2000, "jpeg"), 1024);
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(jpeg)));
        assertEquals(1024, image.getWidth());
        assertEquals(683, image.getHeight());
    }
}
