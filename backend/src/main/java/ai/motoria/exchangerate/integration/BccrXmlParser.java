package ai.motoria.exchangerate.integration;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.StringReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads the answer of {@code ObtenerIndicadoresEconomicosXML} of the BCCR classic web service (add-tipo-cambio-bccr).
 * <p>
 * Expected shape (VERIFY against the official BCCR documentation before production; the BCCR renewed its site in
 * November 2025): an outer {@code <string>} element whose text is another XML document, escaped, with one
 * {@code INGC011_CAT_INDICADORECONOMIC} per day carrying {@code COD_INDICADORINTERNO}, {@code DES_FECHA}
 * (ISO date-time, only the date is used) and {@code NUM_VALOR}. The inner document without the {@code <string>}
 * wrapper is accepted too.
 * <p>
 * Safe parsing: DOCTYPE declarations are rejected (no DTD, no external or internal entities: XXE and entity
 * expansion), on the outer and on the inner document.
 */
public final class BccrXmlParser {

    static final String ROW = "INGC011_CAT_INDICADORECONOMIC";

    private BccrXmlParser() {
    }

    /**
     * @return value per date for the indicator (rows of other indicators are ignored); empty when the BCCR answered
     *         without rows
     * @throws ExchangeRateSourceException when the answer is not the expected XML (not retryable)
     */
    public static Map<LocalDate, BigDecimal> parse(String body, String indicator) {
        if (body == null || body.isBlank()) {
            throw new ExchangeRateSourceException("Empty answer from the BCCR", false);
        }
        Document document = read(body);
        Element root = document.getDocumentElement();
        if ("string".equals(localName(root))) {
            String inner = root.getTextContent();
            if (inner == null || inner.isBlank()) {
                return Map.of();
            }
            if (!inner.trim().startsWith("<")) {
                // The classic service answers an error as plain text inside <string> (invalid token, bad dates).
                throw new ExchangeRateSourceException("The BCCR answered an error instead of data", false);
            }
            document = read(inner);
            root = document.getDocumentElement();
        }
        Map<LocalDate, BigDecimal> values = new LinkedHashMap<>();
        NodeList rows = root.getElementsByTagNameNS("*", ROW);
        if (rows.getLength() == 0) {
            rows = root.getElementsByTagName(ROW);
        }
        if (rows.getLength() == 0 && !localName(root).startsWith("Datos_de_" + ROW)) {
            throw new ExchangeRateSourceException("Unexpected answer from the BCCR", false);
        }
        for (int index = 0; index < rows.getLength(); index++) {
            Element row = (Element) rows.item(index);
            String code = child(row, "COD_INDICADORINTERNO");
            if (code != null && !code.equals(indicator)) {
                continue;
            }
            String date = child(row, "DES_FECHA");
            String value = child(row, "NUM_VALOR");
            if (date == null || value == null || date.length() < 10) {
                throw new ExchangeRateSourceException("A BCCR row without date or value", false);
            }
            try {
                BigDecimal rate = new BigDecimal(value).setScale(4, RoundingMode.HALF_UP);
                if (rate.signum() <= 0) {
                    throw new ExchangeRateSourceException("A BCCR rate that is not positive", false);
                }
                values.put(LocalDate.parse(date.substring(0, 10)), rate);
            } catch (NumberFormatException | DateTimeParseException exception) {
                throw new ExchangeRateSourceException("A BCCR row that cannot be read", false);
            }
        }
        return values;
    }

    private static Document read(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("External entities are not allowed");
            });
            return builder.parse(new InputSource(new StringReader(xml)));
        } catch (ParserConfigurationException | SAXException | IOException exception) {
            throw new ExchangeRateSourceException("The BCCR answer is not valid XML", false);
        }
    }

    private static String child(Element row, String name) {
        for (Node node = row.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element element && name.equals(localName(element))) {
                String text = element.getTextContent();
                return text == null || text.isBlank() ? null : text.trim();
            }
        }
        return null;
    }

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }
}
