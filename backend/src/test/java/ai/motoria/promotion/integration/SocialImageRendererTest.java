package ai.motoria.promotion.integration;

import ai.motoria.promotion.domain.SocialAspect;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * add-promocion-redes D3: cover, photos and closing card at the size of each network; broken photos are skipped.
 */
class SocialImageRendererTest {

    private static byte[] photo(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.ORANGE);
        graphics.fillRect(0, 0, width, height);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", out);
        return out.toByteArray();
    }

    private static SocialImageRenderer.Content content() {
        return new SocialImageRenderer.Content("Toyota Corolla 2021", "₡11 450 000",
                List.of("2021", "45 000 km", "Automática", "San José"),
                List.<String[]>of(new String[]{"Marca", "Toyota"}, new String[]{"Año", "2021"}),
                "Certificado Motoria", true, "motoriacr.com/listings/x");
    }

    @Test
    void portraitImagesForInstagramAndFacebook() throws Exception {
        List<byte[]> images = SocialImageRenderer.render(content(),
                List.of(photo(1600, 1200), "broken".getBytes(), photo(800, 1200)), SocialAspect.PORTRAIT);

        assertEquals(3, images.size());
        for (byte[] jpeg : images) {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(jpeg));
            assertEquals(1080, image.getWidth());
            assertEquals(1350, image.getHeight());
        }
    }

    @Test
    void verticalImagesForTiktokAndNoneWithoutAPhoto() throws Exception {
        List<byte[]> images = SocialImageRenderer.render(content(), List.of(photo(640, 480)), SocialAspect.VERTICAL);
        assertEquals(2, images.size());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> SocialImageRenderer.render(content(), List.of("x".getBytes()), SocialAspect.PORTRAIT));

        BufferedImage first = ImageIO.read(new ByteArrayInputStream(images.get(0)));
        assertEquals(1080, first.getWidth());
        assertEquals(1920, first.getHeight());
    }
}
