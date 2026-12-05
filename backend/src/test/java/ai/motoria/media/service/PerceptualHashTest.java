package ai.motoria.media.service;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * dHash of 64 bits and its lookup bands (F2 design D5).
 */
class PerceptualHashTest {

    @Test
    void sameImageShouldHaveDistanceZero() {
        BufferedImage image = pattern(1280, 960, false);

        assertEquals(0, PerceptualHash.distance(PerceptualHash.dHash(image), PerceptualHash.dHash(image)));
    }

    @Test
    void resizedCopyShouldStayClose() {
        long original = PerceptualHash.dHash(pattern(1280, 960, false));
        long resized = PerceptualHash.dHash(scale(pattern(1280, 960, false), 640, 480));

        assertTrue(PerceptualHash.distance(original, resized) <= 5);
    }

    @Test
    void differentImageShouldBeFarAway() {
        long original = PerceptualHash.dHash(pattern(1280, 960, false));
        long mirrored = PerceptualHash.dHash(pattern(1280, 960, true));

        assertTrue(PerceptualHash.distance(original, mirrored) > 10);
    }

    @Test
    void bandsShouldCoverAllSixtyFourBits() {
        int[] bands = PerceptualHash.bands(-1L);

        assertEquals(6, bands.length);
        assertEquals(2047, bands[0]);
        assertEquals(2047, bands[3]);
        assertEquals(1023, bands[4]);
        assertEquals(1023, bands[5]);
    }

    @Test
    void hashesWithinFiveBitsShouldShareABand() {
        long hash = 0x5A5A5A5A5A5A5A5AL;
        long changed = hash ^ (1L << 63) ^ (1L << 50) ^ (1L << 40) ^ (1L << 28) ^ (1L << 15);
        int[] first = PerceptualHash.bands(hash);
        int[] second = PerceptualHash.bands(changed);

        boolean shared = false;
        for (int index = 0; index < first.length; index++) {
            shared = shared || first[index] == second[index];
        }
        assertEquals(5, PerceptualHash.distance(hash, changed));
        assertTrue(shared);
    }

    /**
     * Horizontal stripes of different brightness; mirrored reverses the brightness order.
     */
    private static BufferedImage pattern(int width, int height, boolean mirrored) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        int stripes = 9;
        for (int index = 0; index < stripes; index++) {
            int level = (index * 97) % 256;
            if (mirrored) {
                level = 255 - level;
            }
            graphics.setColor(new Color(level, level, level));
            graphics.fillRect(index * width / stripes, 0, width / stripes + 1, height);
        }
        graphics.setColor(Color.WHITE);
        graphics.fillOval(width / 3, height / 3, width / 4, height / 4);
        graphics.dispose();
        return image;
    }

    private static BufferedImage scale(BufferedImage source, int width, int height) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        graphics.drawImage(source, 0, 0, width, height, null);
        graphics.dispose();
        return target;
    }
}
