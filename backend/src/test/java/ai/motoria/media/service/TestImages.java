package ai.motoria.media.service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Image fixtures built in memory: a real JPEG with an APP1 EXIF segment whose IFD0 points to a GPS IFD.
 */
final class TestImages {

    private TestImages() {
    }

    static byte[] jpegWithGps(int width, int height) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, width / 2, height);
        graphics.dispose();
        ByteArrayOutputStream encoded = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", encoded);
        byte[] jpeg = encoded.toByteArray();

        byte[] tiff = {
                'M', 'M', 0, 42, 0, 0, 0, 8,
                // IFD0 with two entries: orientation = 1 and the pointer to the GPS IFD
                0, 2,
                0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, 1, 0, 0,
                (byte) 0x88, 0x25, 0, 4, 0, 0, 0, 1, 0, 0, 0, 38,
                0, 0, 0, 0,
                // GPS IFD with one entry: GPSLatitudeRef = "N"
                0, 1,
                0, 1, 0, 2, 0, 0, 0, 2, 'N', 0, 0, 0,
                0, 0, 0, 0};
        byte[] header = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
        int length = 2 + header.length + tiff.length;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(jpeg, 0, 2);
        output.write(0xFF);
        output.write(0xE1);
        output.write(length >> 8);
        output.write(length & 0xFF);
        output.write(header);
        output.write(tiff);
        output.write(jpeg, 2, jpeg.length - 2);
        return output.toByteArray();
    }

    /** Raw search of the "Exif\0\0" header anywhere in the file, independent of {@link ExifReader}. */
    static boolean containsExifMarker(byte[] content) {
        byte[] marker = "Exif\0\0".getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int index = 0; index + marker.length <= content.length; index++) {
            for (int offset = 0; offset < marker.length; offset++) {
                if (content[index + offset] != marker[offset]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
