package ai.motoria.exchangerate.integration;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-tipo-cambio-bccr: answers of ObtenerIndicadoresEconomicosXML, including hostile ones (XXE). */
class BccrXmlParserTest {

    static String row(String indicator, String date, String value) {
        return "<INGC011_CAT_INDICADORECONOMIC><COD_INDICADORINTERNO>" + indicator + "</COD_INDICADORINTERNO>"
                + "<DES_FECHA>" + date + "T00:00:00-06:00</DES_FECHA><NUM_VALOR>" + value + "</NUM_VALOR>"
                + "</INGC011_CAT_INDICADORECONOMIC>";
    }

    /** The classic service wraps the data document, escaped, in a {@code <string>} element. */
    static String wrapped(String... rows) {
        String inner = "<Datos_de_INGC011_CAT_INDICADORECONOMIC>" + String.join("", rows)
                + "</Datos_de_INGC011_CAT_INDICADORECONOMIC>";
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<string xmlns=\"http://ws.sdde.bccr.fi.cr\">"
                + inner.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;") + "</string>";
    }

    @Test
    void readsTheWrappedAnswer() {
        Map<LocalDate, BigDecimal> values = BccrXmlParser.parse(wrapped(
                row("318", "2026-12-21", "506.55000000"), row("318", "2026-12-22", "507.10000000")), "318");
        assertEquals(2, values.size());
        assertEquals(new BigDecimal("506.5500"), values.get(LocalDate.of(2026, 12, 21)));
        assertEquals(new BigDecimal("507.1000"), values.get(LocalDate.of(2026, 12, 22)));
    }

    @Test
    void readsTheDataDocumentWithoutTheWrapperAndIgnoresOtherIndicators() {
        String body = "<Datos_de_INGC011_CAT_INDICADORECONOMIC>" + row("317", "2026-12-21", "500.1")
                + row("318", "2026-12-21", "506.5") + "</Datos_de_INGC011_CAT_INDICADORECONOMIC>";
        Map<LocalDate, BigDecimal> values = BccrXmlParser.parse(body, "317");
        assertEquals(Map.of(LocalDate.of(2026, 12, 21), new BigDecimal("500.1000")), values);
    }

    @Test
    void anAnswerWithoutRowsIsEmpty() {
        assertTrue(BccrXmlParser.parse(wrapped(), "318").isEmpty());
        assertTrue(BccrXmlParser.parse("<string xmlns=\"http://ws.sdde.bccr.fi.cr\"></string>", "318").isEmpty());
    }

    @Test
    void errorsAreRefusedWithoutRetry() {
        for (String body : new String[]{"", "   ", "not xml", "<html><body>Error</body></html>",
                "<string xmlns=\"http://ws.sdde.bccr.fi.cr\">Token no valido</string>",
                wrapped(row("318", "2026-12-21", "abc")), wrapped(row("318", "2026-12-21", "-1")),
                wrapped("<INGC011_CAT_INDICADORECONOMIC><COD_INDICADORINTERNO>318</COD_INDICADORINTERNO>"
                        + "</INGC011_CAT_INDICADORECONOMIC>")}) {
            ExchangeRateSourceException error = assertThrows(ExchangeRateSourceException.class,
                    () -> BccrXmlParser.parse(body, "318"), body);
            assertFalse(error.retryable());
        }
    }

    @Test
    void anExternalEntityIsRejected() {
        String xxe = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY x SYSTEM \"file:///etc/passwd\">]>"
                + "<Datos_de_INGC011_CAT_INDICADORECONOMIC><INGC011_CAT_INDICADORECONOMIC>"
                + "<COD_INDICADORINTERNO>318</COD_INDICADORINTERNO><DES_FECHA>2026-12-21T00:00:00</DES_FECHA>"
                + "<NUM_VALOR>&x;</NUM_VALOR></INGC011_CAT_INDICADORECONOMIC></Datos_de_INGC011_CAT_INDICADORECONOMIC>";
        assertThrows(ExchangeRateSourceException.class, () -> BccrXmlParser.parse(xxe, "318"));
        // The same document escaped inside <string>: the inner parse refuses it too.
        String inner = xxe.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        assertThrows(ExchangeRateSourceException.class,
                () -> BccrXmlParser.parse("<string xmlns=\"http://ws.sdde.bccr.fi.cr\">" + inner + "</string>", "318"));
    }

    @Test
    void entityExpansionIsRejected() {
        String bomb = "<?xml version=\"1.0\"?><!DOCTYPE d [<!ENTITY a \"aaaaaaaaaa\"><!ENTITY b \"&a;&a;&a;&a;\">]>"
                + "<string>&b;</string>";
        assertThrows(ExchangeRateSourceException.class, () -> BccrXmlParser.parse(bomb, "318"));
    }
}
