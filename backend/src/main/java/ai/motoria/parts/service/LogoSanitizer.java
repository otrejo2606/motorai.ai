package ai.motoria.parts.service;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks and cleans a brand logo before it goes to the public bucket (add-marketplace-accesorios). PNG and JPEG are decoded
 * and re-encoded as PNG (no metadata, no trailing data); SVG is parsed without DTD or external entities and only an
 * allowlist of shapes, gradients and text with plain presentation attributes is kept (no scripts, events, styles,
 * external references, images or foreign objects). Anything else is rejected.
 */
public final class LogoSanitizer {

    public static final String PNG = "image/png";
    public static final String SVG = "image/svg+xml";
    static final int MAX_SIDE = 2000;

    /** Clean logo ready to publish. */
    public record Logo(byte[] content, String contentType, String extension) {
    }

    /** Rejected logo; {@code tooLarge} tells the size apart from an invalid file. */
    public static final class InvalidLogoException extends Exception {
        private final boolean tooLarge;

        InvalidLogoException(String message, boolean tooLarge) {
            super(message);
            this.tooLarge = tooLarge;
        }

        public boolean tooLarge() {
            return tooLarge;
        }
    }

    private static final Set<String> ELEMENTS = Set.of("svg", "g", "path", "rect", "circle", "ellipse", "line",
            "polyline", "polygon", "text", "tspan", "defs", "lineargradient", "radialgradient", "stop", "title",
            "desc", "clippath", "use", "symbol");

    private static final Set<String> ATTRIBUTES = Set.of("id", "class", "d", "x", "y", "x1", "y1", "x2", "y2", "cx",
            "cy", "r", "rx", "ry", "fx", "fy", "width", "height", "viewbox", "points", "fill", "fill-opacity",
            "fill-rule", "stroke", "stroke-width", "stroke-linecap", "stroke-linejoin", "stroke-miterlimit",
            "stroke-dasharray", "stroke-dashoffset", "stroke-opacity", "opacity", "transform", "offset", "stop-color",
            "stop-opacity", "gradientunits", "gradienttransform", "spreadmethod", "font-family", "font-size",
            "font-weight", "font-style", "text-anchor", "letter-spacing", "dominant-baseline", "clip-path",
            "clip-rule", "preserveaspectratio", "xmlns", "version", "href", "dx", "dy");

    /** Values that run code or load content (checked lowercase, without spaces). */
    private static final List<String> ACTIVE_VALUES = List.of("javascript:", "vbscript:", "data:", "expression(",
            "image-set(", "image(", "src(", "element(", "cross-fade(", "paint(", "-moz-binding", "behavior:");

    private LogoSanitizer() {
    }

    public static Logo sanitizeBase64(String base64, int maxBytes) throws InvalidLogoException {
        String value = base64 == null ? "" : base64.strip();
        int comma = value.indexOf(',');
        if (value.startsWith("data:") && comma > 0) {
            value = value.substring(comma + 1);
        }
        byte[] bytes;
        try {
            bytes = Base64.getMimeDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            throw new InvalidLogoException("The file is not valid base64", false);
        }
        return sanitize(bytes, maxBytes);
    }

    public static Logo sanitize(byte[] bytes, int maxBytes) throws InvalidLogoException {
        if (bytes == null || bytes.length == 0) {
            throw new InvalidLogoException("Empty file", false);
        }
        if (bytes.length > maxBytes) {
            throw new InvalidLogoException("The logo is too large", true);
        }
        if (isPng(bytes) || isJpeg(bytes)) {
            return new Logo(reencode(bytes), PNG, "png");
        }
        if (looksLikeSvg(bytes)) {
            return new Logo(cleanSvg(bytes), SVG, "svg");
        }
        throw new InvalidLogoException("Only PNG, JPEG or SVG", false);
    }

    static boolean isPng(byte[] bytes) {
        return bytes.length > 8 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
    }

    static boolean isJpeg(byte[] bytes) {
        return bytes.length > 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
    }

    static boolean looksLikeSvg(byte[] bytes) {
        String head = new String(bytes, 0, Math.min(bytes.length, 4096), StandardCharsets.UTF_8)
                .replace("\uFEFF", "").toLowerCase(Locale.ROOT);
        return head.contains("<svg");
    }

    private static byte[] reencode(byte[] bytes) throws InvalidLogoException {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new InvalidLogoException("The image cannot be read", false);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) {
                    throw new InvalidLogoException("The image is too large", true);
                }
                BufferedImage image = reader.read(0);
                BufferedImage clean = new BufferedImage(image.getWidth(), image.getHeight(),
                        BufferedImage.TYPE_INT_ARGB);
                clean.getGraphics().drawImage(image, 0, 0, null);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                ImageIO.write(clean, "png", out);
                return out.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            throw new InvalidLogoException("The image cannot be read", false);
        }
    }

    static byte[] cleanSvg(byte[] bytes) throws InvalidLogoException {
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            document = builder.parse(new ByteArrayInputStream(bytes));
        } catch (ParserConfigurationException | SAXException | IOException exception) {
            throw new InvalidLogoException("The SVG cannot be read", false);
        }
        Element root = document.getDocumentElement();
        if (root == null || !"svg".equalsIgnoreCase(localName(root))) {
            throw new InvalidLogoException("The file is not an SVG", false);
        }
        clean(root);
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(root), new StreamResult(out));
            return out.toByteArray();
        } catch (TransformerException exception) {
            throw new InvalidLogoException("The SVG cannot be written", false);
        }
    }

    private static void clean(Element element) {
        NamedNodeMap attributes = element.getAttributes();
        List<Attr> drop = new ArrayList<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            Attr attribute = (Attr) attributes.item(i);
            String name = attribute.getName().toLowerCase(Locale.ROOT);
            String local = name.contains(":") ? name.substring(name.indexOf(':') + 1) : name;
            if (name.startsWith("xmlns")) {
                // Namespace declarations are kept: they do not run anything.
                continue;
            }
            if (!ATTRIBUTES.contains(local) || unsafeValue(local, attribute.getValue())) {
                drop.add(attribute);
            }
        }
        drop.forEach(element::removeAttributeNode);
        List<Node> children = new ArrayList<>();
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            children.add(child);
        }
        for (Node child : children) {
            if (child.getNodeType() == Node.ELEMENT_NODE) {
                if (ELEMENTS.contains(localName(child).toLowerCase(Locale.ROOT))) {
                    clean((Element) child);
                } else {
                    element.removeChild(child);
                }
            } else if (child.getNodeType() != Node.TEXT_NODE) {
                // Comments, processing instructions, CDATA and entity references go.
                element.removeChild(child);
            }
        }
    }

    static boolean unsafeValue(String name, String value) {
        String v = value == null ? "" : value.replaceAll("\\s", "").toLowerCase(Locale.ROOT);
        if (name.equals("href")) {
            return !v.startsWith("#");
        }
        // CSS escapes (u\72l(, \69mport) hide keywords from any text check, and at-rules, image-set(), src() and the
        // like load content without url(): the attribute is dropped.
        if (v.indexOf('\\') >= 0 || v.indexOf('@') >= 0) {
            return true;
        }
        for (String active : ACTIVE_VALUES) {
            if (v.contains(active)) {
                return true;
            }
        }
        return v.contains("url(") && !v.matches(".*url\\(#[a-z0-9_.-]+\\).*");
    }

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }
}
