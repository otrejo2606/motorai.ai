package ai.motoria.media.service;

import java.awt.image.BufferedImage;

/**
 * Difference hash (dHash) of 64 bits in pure Java (F2 design D5). The oriented image is reduced by area averaging to
 * a 9 x 8 grid of luminance values; each bit says whether a cell is brighter than its right neighbour. Re-encoding,
 * resizing and small color changes keep the hash within a few bits; a different photo lands far away.
 * <p>
 * The hash is split in six bands (11, 11, 11, 11, 10 and 10 bits) stored in indexed columns: two hashes at Hamming
 * distance 5 or less always share at least one band, so a lookup by bands finds every match inside that threshold.
 */
public final class PerceptualHash {

    public static final int BANDS = 6;
    static final int GRID_WIDTH = 9;
    static final int GRID_HEIGHT = 8;
    private static final int[] BAND_BITS = {11, 11, 11, 11, 10, 10};
    private static final int MAX_SAMPLES_PER_AXIS = 24;

    private PerceptualHash() {
    }

    public static long dHash(BufferedImage image) {
        double[][] luminance = reduce(image);
        long hash = 0L;
        for (int row = 0; row < GRID_HEIGHT; row++) {
            for (int column = 0; column < GRID_WIDTH - 1; column++) {
                hash = hash << 1;
                if (luminance[row][column] > luminance[row][column + 1]) {
                    hash = hash | 1L;
                }
            }
        }
        return hash;
    }

    public static int distance(long first, long second) {
        return Long.bitCount(first ^ second);
    }

    /**
     * Band values from the most significant bits to the least significant ones.
     */
    public static int[] bands(long hash) {
        int[] bands = new int[BANDS];
        int shift = 64;
        for (int index = 0; index < BANDS; index++) {
            shift -= BAND_BITS[index];
            long mask = (1L << BAND_BITS[index]) - 1L;
            bands[index] = (int) ((hash >>> shift) & mask);
        }
        return bands;
    }

    /**
     * Area average of each grid cell. Large photos are sampled with a bounded number of points per cell axis so the
     * cost does not grow with the resolution.
     */
    static double[][] reduce(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        double[][] result = new double[GRID_HEIGHT][GRID_WIDTH];
        for (int row = 0; row < GRID_HEIGHT; row++) {
            int y0 = row * height / GRID_HEIGHT;
            int y1 = Math.max(y0 + 1, (row + 1) * height / GRID_HEIGHT);
            int stepY = Math.max(1, (y1 - y0) / MAX_SAMPLES_PER_AXIS);
            for (int column = 0; column < GRID_WIDTH; column++) {
                int x0 = column * width / GRID_WIDTH;
                int x1 = Math.max(x0 + 1, (column + 1) * width / GRID_WIDTH);
                int stepX = Math.max(1, (x1 - x0) / MAX_SAMPLES_PER_AXIS);
                double sum = 0.0;
                int count = 0;
                for (int y = y0; y < y1 && y < height; y += stepY) {
                    for (int x = x0; x < x1 && x < width; x += stepX) {
                        sum += luminance(image.getRGB(x, y));
                        count++;
                    }
                }
                result[row][column] = count == 0 ? 0.0 : sum / count;
            }
        }
        return result;
    }

    private static double luminance(int rgb) {
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        return 0.299 * red + 0.587 * green + 0.114 * blue;
    }
}
