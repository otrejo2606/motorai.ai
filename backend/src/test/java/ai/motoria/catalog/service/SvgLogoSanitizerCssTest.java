package ai.motoria.catalog.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Audit B1: CSS escapes, at-rules and loading functions are rejected in styles and in attribute values. */
class SvgLogoSanitizerCssTest {

    private static byte[] svg(String body) {
        return ("<svg xmlns='http://www.w3.org/2000/svg' xmlns:x='http://www.w3.org/1999/xlink'>" + body + "</svg>")
                .getBytes(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "<style>@\\69mport 'https://evil.example/x.css';</style>",
            "<style>rect{fill:u\\72l(https://evil.example/p)}</style><rect/>",
            "<rect style='background:image-set(\"https://evil.example/t\" 1x)'/>",
            "<rect style='background:-webkit-image-set(\"https://evil.example/t\" 1x)'/>",
            "<rect fill='u\\72l(https://evil.example/p)'/>",
            "<style><![CDATA[@import url(https://e/x)]]></style>",
            "<style>@font-face{font-family:x;src:local(x)} text{font-family:x}</style>",
            "<style>@namespace x 'https://e';</style>",
            "<rect style='background:src(\"https://evil.example/t\")'/>",
            "<rect style='width:expression(alert(1))'/>",
            "<rect fill='image(\"https://evil.example/t\")'/>",
    })
    void activeCssIsRejected(String body) {
        assertThrows(SvgLogoSanitizer.Rejected.class, () -> SvgLogoSanitizer.sanitize(svg(body)));
    }

    @Test
    void plainStylesAndInternalReferencesAreKept() {
        assertDoesNotThrow(() -> SvgLogoSanitizer.sanitize(svg(
                "<style>.a{fill:#c00;stroke:url(#g)}</style><linearGradient id='g'/>"
                        + "<rect class='a' style='fill:red;opacity:.5' fill='url(#g)'/>")));
    }
}
