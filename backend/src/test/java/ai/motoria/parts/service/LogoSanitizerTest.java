package ai.motoria.parts.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-marketplace-accesorios: logos of product brands are re-encoded (PNG/JPEG) or sanitized (SVG). */
class LogoSanitizerTest {

    private static byte[] image(String format) throws IOException {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, format, out);
        return out.toByteArray();
    }

    @Test
    void reencodesJpegAsPng() throws Exception {
        LogoSanitizer.Logo logo = LogoSanitizer.sanitize(image("jpg"), 262_144);
        assertEquals(LogoSanitizer.PNG, logo.contentType());
        BufferedImage read = ImageIO.read(new ByteArrayInputStream(logo.content()));
        assertNotNull(read);
        assertEquals(40, read.getWidth());
    }

    @Test
    void acceptsADataUrl() throws Exception {
        String base64 = "data:image/png;base64," + Base64.getEncoder().encodeToString(image("png"));
        assertEquals("png", LogoSanitizer.sanitizeBase64(base64, 262_144).extension());
    }

    @Test
    void cleansAnSvg() throws Exception {
        String svg = "<?xml version=\"1.0\"?><!-- c --><svg xmlns=\"http://www.w3.org/2000/svg\" "
                + "xmlns:xlink=\"http://www.w3.org/1999/xlink\" viewBox=\"0 0 100 20\" onload=\"alert(1)\">"
                + "<script>alert(1)</script><style>*{}</style>"
                + "<a href=\"https://evil\"><rect width=\"10\" height=\"10\"/></a>"
                + "<image href=\"https://evil/x.png\"/><foreignObject><div>x</div></foreignObject>"
                + "<text x=\"0\" y=\"15\" fill=\"url(#g)\" style=\"x\" onclick=\"y\">MARCA</text>"
                + "<use xlink:href=\"https://evil#a\"/><use href=\"#g\"/>"
                + "<path d=\"M0 0h10\" fill=\"url(javascript:alert(1))\"/></svg>";
        LogoSanitizer.Logo logo = LogoSanitizer.sanitize(svg.getBytes(StandardCharsets.UTF_8), 262_144);
        String clean = new String(logo.content(), StandardCharsets.UTF_8);
        assertEquals(LogoSanitizer.SVG, logo.contentType());
        assertFalse(clean.contains("script"));
        assertFalse(clean.contains("onload"));
        assertFalse(clean.contains("onclick"));
        assertFalse(clean.contains("style"));
        assertFalse(clean.contains("evil"));
        assertFalse(clean.contains("foreignObject"));
        assertFalse(clean.contains("javascript"));
        assertTrue(clean.contains("MARCA"));
        assertTrue(clean.contains("url(#g)"));
        assertTrue(clean.contains("href=\"#g\""));
    }

    @Test
    void refusesDoctypesAndOtherFiles() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<svg xmlns=\"http://www.w3.org/2000/svg\"><text>&x;</text></svg>";
        assertThrows(LogoSanitizer.InvalidLogoException.class,
                () -> LogoSanitizer.sanitize(xxe.getBytes(StandardCharsets.UTF_8), 262_144));
        assertThrows(LogoSanitizer.InvalidLogoException.class,
                () -> LogoSanitizer.sanitize("GIF89a....".getBytes(StandardCharsets.UTF_8), 262_144));
        LogoSanitizer.InvalidLogoException large = assertThrows(LogoSanitizer.InvalidLogoException.class,
                () -> LogoSanitizer.sanitize(new byte[300_000], 262_144));
        assertTrue(large.tooLarge());
    }

    /** Audit B1: CSS escapes, at-rules and loading functions in attribute values are dropped. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {
            "u\\72l(https://evil.example/p)", "\\69mport", "image-set(\"https://evil.example/t\" 1x)",
            "src(\"https://evil.example/t\")", "@import url(https://e/x)", "expression(alert(1))"})
    void activeCssValuesAreDropped(String value) {
        assertTrue(LogoSanitizer.unsafeValue("fill", value), value);
    }

    @Test
    void escapedUrlIsRemovedFromTheSvg() throws Exception {
        String svg = "<svg xmlns='http://www.w3.org/2000/svg'><rect fill='u\\72l(https://evil.example/p)' "
                + "stroke='#c00'/></svg>";
        String cleaned = new String(LogoSanitizer.cleanSvg(svg.getBytes(StandardCharsets.UTF_8)), StandardCharsets.UTF_8);
        assertFalse(cleaned.contains("evil"), cleaned);
        assertTrue(cleaned.contains("#c00"), cleaned);
        assertFalse(LogoSanitizer.unsafeValue("fill", "url(#grad)"));
    }
}
