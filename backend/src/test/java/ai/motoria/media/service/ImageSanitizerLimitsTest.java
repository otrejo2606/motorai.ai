package ai.motoria.media.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.file.SafeImages;
import ai.motoria.common.file.TestImages;
import ai.motoria.media.exception.MediaErrorCodes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit M2: the decoded photo never passes about 24 MP; bombs are refused on the header. */
class ImageSanitizerLimitsTest {

    @Test
    void decodedBitmapLimitIsAbout24Megapixels() {
        assertEquals(24_000_000L, new ImageSanitizer().maxDecodedPixels);
        assertEquals(24_000_000L, SafeImages.MAX_DECODED_PIXELS);
    }

    @Test
    void photoOverTheLimitIsDecodedSubsampled() {
        ImageSanitizer sanitizer = new ImageSanitizer();
        sanitizer.maxDecodedPixels = 1_000_000L;
        ImageSanitizer.DecodedImage decoded = sanitizer.decode(TestImages.encoded(2000, 1500, "jpeg"), MediaPolicy.JPEG);
        assertTrue((long) decoded.width() * decoded.height() <= 1_000_000L, decoded.width() + "x" + decoded.height());
        assertEquals(1000, decoded.width(), "subsampled by 2, keeping the aspect ratio");
    }

    @Test
    void bombIsRefusedAsTooLarge() {
        BusinessRuleException refused = assertThrows(BusinessRuleException.class,
                () -> new ImageSanitizer().decode(TestImages.pngBomb(11_000, 11_000), MediaPolicy.PNG));
        assertEquals(MediaErrorCodes.MEDIA_IMAGE_TOO_LARGE, refused.getCode());
        BusinessRuleException header = assertThrows(BusinessRuleException.class,
                () -> new ImageSanitizer().checkDimensions(TestImages.pngBomb(20_000, 100)));
        assertEquals(MediaErrorCodes.MEDIA_IMAGE_TOO_LARGE, header.getCode());
    }
}
