package ai.motoria.common.file;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit M1/M2: images are measured on the header and decoded subsampled under a pixel limit. */
class SafeImagesTest {

    @Test
    void dimensionsComeFromTheHeader() throws IOException {
        SafeImages.Dimensions dimensions = SafeImages.dimensions(TestImages.pngBomb(100_000, 90_000));
        assertEquals(100_000, dimensions.width());
        assertEquals(90_000, dimensions.height());
    }

    @Test
    void bombIsRefusedBeforeDecoding() {
        byte[] bomb = TestImages.pngBomb(50_000, 50_000);
        assertTrue(bomb.length < 10_000, String.valueOf(bomb.length));
        assertThrows(SafeImages.TooLarge.class, () -> SafeImages.decode(bomb, 12_000, 60_000_000L, 24_000_000L, 0));
        assertThrows(SafeImages.TooLarge.class, () -> SafeImages.checkDimensions(bomb, 12_000, 60_000_000L));
    }

    @Test
    void largeImageIsDecodedSubsampledUnderTheLimit() throws IOException {
        for (String format : new String[]{"png", "jpeg"}) {
            SafeImages.Decoded decoded = SafeImages.decode(TestImages.encoded(2000, 1500, format), 12_000, 60_000_000L,
                    1_000_000L, 0);
            assertEquals(2000, decoded.sourceWidth());
            assertTrue((long) decoded.image().getWidth() * decoded.image().getHeight() <= 1_000_000L,
                    format + " " + decoded.image().getWidth() + "x" + decoded.image().getHeight());
        }
    }

    @Test
    void smallImageIsDecodedAtFullSize() throws IOException {
        SafeImages.Decoded decoded = SafeImages.decode(TestImages.encoded(640, 480, "png"), 12_000, 60_000_000L,
                24_000_000L, 0);
        assertEquals(640, decoded.image().getWidth());
        assertEquals(480, decoded.image().getHeight());
    }

    @Test
    void targetSideSubsamplesWithoutGoingUnderIt() {
        assertEquals(1, SafeImages.subsampling(1600, 1200, 24_000_000L, 1600));
        assertEquals(2, SafeImages.subsampling(4000, 3000, 24_000_000L, 1600));
        assertEquals(5, SafeImages.subsampling(8000, 8000, 24_000_000L, 1600));
        // 8000 x 6000 = 48 MP: factor 2 keeps it under 24 MP even without a target.
        assertEquals(2, SafeImages.subsampling(8000, 6000, 24_000_000L, 0));
    }

    @Test
    void unreadableContentIsAnIoError() {
        assertThrows(IOException.class, () -> SafeImages.dimensions(new byte[]{1, 2, 3}));
        assertThrows(IOException.class, () -> SafeImages.decode(new byte[0], 10, 10, 10, 0));
    }
}
