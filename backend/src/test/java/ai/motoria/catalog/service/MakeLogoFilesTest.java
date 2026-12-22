package ai.motoria.catalog.service;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-logos-marcas: type read from the content, size limits and the SVG sanitizer (active content is rejected). */
class MakeLogoFilesTest {

    private static final String CLEAN = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- Created with Inkscape -->
            <svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink"
                 xmlns:inkscape="http://www.inkscape.org/namespaces/inkscape"
                 xmlns:sodipodi="http://sodipodi.sourceforge.net/DTD/sodipodi-0.dtd"
                 xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#"
                 viewBox="0 0 100 40" inkscape:version="1.2">
              <metadata><rdf:RDF><rdf:Description/></rdf:RDF></metadata>
              <sodipodi:namedview id="base"/>
              <defs><linearGradient id="g"><stop offset="0" stop-color="#EB0A1E"/></linearGradient></defs>
              <style>.a{fill:url(#g)}</style>
              <g inkscape:label="Layer 1"><path class="a" d="M0 0h100v40H0z" fill="#EB0A1E"/>
                <use xlink:href="#g"/><text x="5" y="30">MARCA</text></g>
            </svg>
            """;

    private static byte[] svg(String body) {
        return ("<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" viewBox=\"0 0 10 10\">"
                + body + "</svg>").getBytes(StandardCharsets.UTF_8);
    }

    private static String reason(byte[] content) {
        return assertThrows(SvgLogoSanitizer.Rejected.class, () -> MakeLogoFiles.check(content)).getMessage();
    }

    @Test
    void cleanSvgKeepsTheDrawingAndDropsTheEditorData() throws Exception {
        MakeLogoFiles.Checked checked = MakeLogoFiles.check(CLEAN.getBytes(StandardCharsets.UTF_8));
        String out = new String(checked.content(), StandardCharsets.UTF_8);

        assertEquals("image/svg+xml", checked.contentType());
        assertEquals("svg", checked.extension());
        assertTrue(out.contains("M0 0h100v40H0z"));
        assertTrue(out.contains("#EB0A1E"));
        assertTrue(out.contains("MARCA"));
        assertTrue(out.contains("url(#g)"));
        assertFalse(out.contains("inkscape"));
        assertFalse(out.contains("sodipodi"));
        assertFalse(out.contains("metadata"));
        assertFalse(out.contains("rdf"));
        assertFalse(out.contains("Created with"));
    }

    @Test
    void scriptIsRejected() {
        assertTrue(reason(svg("<script>alert(1)</script>")).contains("script"));
        assertTrue(reason(svg("<script xlink:href=\"https://evil.example/x.js\"/>")).contains("script"));
    }

    @Test
    void eventHandlersAreRejected() {
        reason("<svg xmlns=\"http://www.w3.org/2000/svg\" onload=\"alert(1)\"/>".getBytes(StandardCharsets.UTF_8));
        reason(svg("<rect width=\"1\" height=\"1\" onclick=\"alert(1)\"/>"));
        reason(svg("<rect width=\"1\" height=\"1\" ONMOUSEOVER=\"alert(1)\"/>"));
    }

    @Test
    void foreignObjectAndOtherNamespacesAreRejected() {
        reason(svg("<foreignObject><div xmlns=\"http://www.w3.org/1999/xhtml\">x</div></foreignObject>"));
        reason(svg("<html:div xmlns:html=\"http://www.w3.org/1999/xhtml\">x</html:div>"));
        reason(svg("<iframe src=\"https://evil.example\"/>"));
    }

    @Test
    void linksAndExternalReferencesAreRejected() {
        reason(svg("<a href=\"https://evil.example\"><rect width=\"1\" height=\"1\"/></a>"));
        reason(svg("<use xlink:href=\"https://evil.example/sprite.svg#x\"/>"));
        reason(svg("<use href=\"javascript:alert(1)\"/>"));
        reason(svg("<image href=\"https://evil.example/tracker.png\" width=\"1\" height=\"1\"/>"));
        reason(svg("<rect width=\"1\" height=\"1\" fill=\"url(https://evil.example/x.svg#p)\"/>"));
        reason(svg("<rect width=\"1\" height=\"1\" style=\"fill:url('http://evil.example/p')\"/>"));
        reason(svg("<style>@import url(https://evil.example/x.css);</style>"));
        reason(svg("<style>.a{background:url(//evil.example/p.png)}</style>"));
        reason(svg("<animate attributeName=\"href\" to=\"javascript:alert(1)\"/>"));
        reason(svg("<set attributeName=\"onclick\" to=\"alert(1)\"/>"));
    }

    @Test
    void doctypeAndEntitiesAreRejected() {
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE svg [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
                <svg xmlns="http://www.w3.org/2000/svg"><text>&xxe;</text></svg>
                """;
        reason(xxe.getBytes(StandardCharsets.UTF_8));
        String bomb = """
                <?xml version="1.0"?>
                <!DOCTYPE svg [<!ENTITY a "aaaaaaaaaa"><!ENTITY b "&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;">]>
                <svg xmlns="http://www.w3.org/2000/svg"><text>&b;</text></svg>
                """;
        reason(bomb.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void plainPublicSvgDoctypeOfTheEditorsIsAccepted() throws Exception {
        String svg = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE svg PUBLIC "-//W3C//DTD SVG 1.1//EN" "http://www.w3.org/Graphics/SVG/1.1/DTD/svg11.dtd">
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><path d="M0 0h10v10z"/></svg>
                """;
        String out = new String(MakeLogoFiles.check(svg.getBytes(StandardCharsets.UTF_8)).content(), StandardCharsets.UTF_8);
        assertFalse(out.contains("DOCTYPE"));
        assertTrue(out.contains("M0 0h10v10z"));
        // The same DOCTYPE with an internal subset (entities) is still rejected.
        reason(svg.replace("svg11.dtd\">", "svg11.dtd\" [<!ENTITY x \"y\">]>").getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void embeddedRasterImageIsAllowed() throws Exception {
        MakeLogoFiles.check(svg("<image width=\"1\" height=\"1\" xlink:href=\"data:image/png;base64,iVBORw0KGgo=\"/>"));
        reason(svg("<image width=\"1\" height=\"1\" href=\"data:image/svg+xml;base64,PHN2Zy8+\"/>"));
    }

    @Test
    void notAnSvgOrWrongRootIsRejected() {
        reason("<html><body>x</body></html>".getBytes(StandardCharsets.UTF_8));
        reason("<?xml version=\"1.0\"?><svg><rect/></svg>".getBytes(StandardCharsets.UTF_8));
        reason("GIF89a....".getBytes(StandardCharsets.US_ASCII));
        reason(new byte[0]);
    }

    @Test
    void largerThan200KbIsRejected() {
        String big = "<rect width=\"1\" height=\"1\"/>".repeat(8000);
        assertTrue(reason(svg(big)).contains("200 KB"));
    }

    @Test
    void pngIsRewrittenWithTheSamePixels() throws Exception {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(3, 4, 0xFFEB0A1E);
        image.setRGB(10, 10, 0x80007F75);
        MakeLogoFiles.Checked checked = MakeLogoFiles.check(png(image));

        assertEquals("image/png", checked.contentType());
        BufferedImage back = ImageIO.read(new java.io.ByteArrayInputStream(checked.content()));
        assertEquals(40, back.getWidth());
        assertEquals(0xFFEB0A1E, back.getRGB(3, 4));
        assertEquals(0x80007F75, back.getRGB(10, 10));
    }

    @Test
    void hugePngIsRejectedBeforeDecoding() throws Exception {
        BufferedImage image = new BufferedImage(3000, 1, BufferedImage.TYPE_BYTE_BINARY);
        assertTrue(reason(png(image)).contains("2048"));
    }

    @Test
    void webpHeaderIsChecked() throws Exception {
        byte[] webp = new byte[40];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, webp, 0, 4);
        System.arraycopy("WEBPVP8X".getBytes(StandardCharsets.US_ASCII), 0, webp, 8, 8);
        webp[24] = 99; // width 100
        webp[27] = 49; // height 50
        assertEquals("image/webp", MakeLogoFiles.check(webp).contentType());
        assertArrayEquals(webp, MakeLogoFiles.check(webp).content());
    }

    /** The logos of the demo (deploy/demo/seed/logos) all pass the sanitizer as they are stored. */
    @Test
    void demoLogosPassTheSanitizer() throws IOException {
        Path folder = Path.of("..", "deploy", "demo", "seed", "logos");
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> files;
        try (Stream<Path> stream = Files.list(folder)) {
            files = stream.filter(path -> path.toString().matches(".*\\.(svg|png|webp)$")).sorted().toList();
        }
        for (Path file : files) {
            byte[] content = Files.readAllBytes(file);
            try {
                MakeLogoFiles.check(content);
            } catch (SvgLogoSanitizer.Rejected rejected) {
                throw new AssertionError(file.getFileName() + ": " + rejected.getMessage());
            }
        }
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }
}
