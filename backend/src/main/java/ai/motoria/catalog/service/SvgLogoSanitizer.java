package ai.motoria.catalog.service;

import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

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
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sanitizer of the SVG logos of the makes (add-logos-marcas, design D3). The logo is served from the public bucket and
 * can be opened on its own, so anything active is <b>rejected</b>, never repaired: scripts, event handlers,
 * {@code foreignObject}, embedded documents, links or references outside the file, {@code javascript:} and
 * {@code data:} other than a raster image, CSS imports and a DOCTYPE (no entities, no XXE). What only describes the
 * file and is never drawn (metadata, editor elements and attributes of Inkscape, Sodipodi, Illustrator, RDF) is
 * removed. Shapes, colors and text are kept as they are: the logo is never altered.
 */
public final class SvgLogoSanitizer {

    static final String SVG_NS = "http://www.w3.org/2000/svg";
    static final String XLINK_NS = "http://www.w3.org/1999/xlink";
    static final String XML_NS = XMLConstants.XML_NS_URI;

    /** Drawing elements of SVG 1.1 / 2 that never run code nor load anything by themselves. */
    private static final Set<String> ALLOWED = Set.of(
            "svg", "g", "defs", "symbol", "use", "path", "rect", "circle", "ellipse", "line", "polyline", "polygon",
            "text", "tspan", "textPath", "linearGradient", "radialGradient", "stop", "clipPath", "mask", "pattern",
            "marker", "style", "title", "desc", "image", "switch",
            "filter", "feBlend", "feColorMatrix", "feComponentTransfer", "feComposite", "feConvolveMatrix",
            "feDiffuseLighting", "feDisplacementMap", "feDistantLight", "feDropShadow", "feFlood", "feFuncA",
            "feFuncB", "feFuncG", "feFuncR", "feGaussianBlur", "feMerge", "feMergeNode", "feMorphology", "feOffset",
            "fePointLight", "feSpecularLighting", "feSpotLight", "feTile", "feTurbulence");

    /** SVG elements removed without a trace: they are not drawn. */
    private static final Set<String> DROPPED = Set.of("metadata");

    /** Elements that make the file active or load other content: the logo is rejected. */
    private static final Set<String> FORBIDDEN = Set.of(
            "script", "foreignObject", "iframe", "embed", "object", "a", "animate", "animateMotion",
            "animateTransform", "animateColor", "set", "handler", "listener", "audio", "video", "canvas",
            "discard", "feImage", "font-face-uri", "cursor");

    /** CSS that runs code or loads content by another way than {@code url()} (checked on the value without spaces). */
    private static final List<String> ACTIVE_CSS = List.of("expression(", "javascript:", "vbscript:", "-moz-binding",
            "behavior:", "image-set(", "image(", "src(", "element(", "cross-fade(", "paint(");

    private static final Pattern URL_FUNCTION = Pattern.compile("url\\s*\\(\\s*['\"]?\\s*([^'\")\\s]*)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern RASTER_DATA_URI = Pattern.compile("^data:image/(png|jpeg|jpg|webp|gif);base64,[A-Za-z0-9+/=\\s]+$");

    private SvgLogoSanitizer() {
    }

    /** The logo is not acceptable; {@code reason} is for the ADMIN (English, stable). */
    public static final class Rejected extends Exception {
        public Rejected(String reason) {
            super(reason);
        }
    }

    /**
     * Returns the cleaned SVG in UTF-8, or throws {@link Rejected} when the file is not a plain drawing.
     */
    public static byte[] sanitize(byte[] content) throws Rejected {
        Document document = parse(content);
        Element root = document.getDocumentElement();
        if (root == null || !SVG_NS.equals(root.getNamespaceURI()) || !"svg".equals(root.getLocalName())) {
            throw new Rejected("The file is not an SVG image");
        }
        clean(root);
        // Comments and processing instructions around the root (a stylesheet link, for example) go away too.
        for (Node child = document.getFirstChild(); child != null; ) {
            Node next = child.getNextSibling();
            if (child != root) {
                document.removeChild(child);
            }
            child = next;
        }
        return serialize(document);
    }

    /**
     * The plain DOCTYPE that editors write (a public identifier, no internal subset: no entities). It is removed
     * before parsing; any other DOCTYPE is rejected by the parser.
     */
    private static final Pattern PLAIN_SVG_DOCTYPE = Pattern.compile(
            "<!DOCTYPE\\s+svg\\s+PUBLIC\\s+\"[^\"\\[\\]<>]*\"\\s+\"[^\"\\[\\]<>]*\"\\s*>");

    static byte[] withoutPlainDoctype(byte[] content) {
        // ISO-8859-1 maps every byte to one char and back: the rest of the file is kept byte for byte.
        String text = new String(content, StandardCharsets.ISO_8859_1);
        Matcher matcher = PLAIN_SVG_DOCTYPE.matcher(text);
        if (!matcher.find()) {
            return content;
        }
        return (text.substring(0, matcher.start()) + text.substring(matcher.end())).getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Document parse(byte[] original) throws Rejected {
        byte[] content = withoutPlainDoctype(original);
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(null);
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("External entities are not allowed");
            });
            return builder.parse(new InputSource(new ByteArrayInputStream(content)));
        } catch (SAXException exception) {
            throw new Rejected("The SVG is not well-formed XML or declares a DOCTYPE");
        } catch (ParserConfigurationException | IOException exception) {
            throw new Rejected("The SVG could not be read");
        }
    }

    private static void clean(Element element) throws Rejected {
        String name = element.getLocalName();
        String namespace = element.getNamespaceURI();
        if (SVG_NS.equals(namespace)) {
            if (FORBIDDEN.contains(name)) {
                throw new Rejected("The SVG contains a forbidden element: " + name);
            }
            if (!ALLOWED.contains(name)) {
                throw new Rejected("The SVG contains an element that is not allowed: " + name);
            }
        } else {
            // An element of another namespace (XHTML, for example) would be shown by a browser: rejected.
            throw new Rejected("The SVG contains an element of another namespace: " + element.getNodeName());
        }
        cleanAttributes(element);
        if ("style".equals(name)) {
            checkCss(element.getTextContent());
        }
        if ("image".equals(name)) {
            String href = href(element);
            if (href == null || !RASTER_DATA_URI.matcher(href.trim()).matches()) {
                throw new Rejected("An image inside the SVG must be an embedded PNG, JPEG, WEBP or GIF");
            }
        }
        List<Node> children = new ArrayList<>();
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            children.add(child);
        }
        for (Node child : children) {
            switch (child.getNodeType()) {
                case Node.ELEMENT_NODE -> {
                    Element childElement = (Element) child;
                    if (isEditorNamespace(childElement.getNamespaceURI())
                            || (SVG_NS.equals(childElement.getNamespaceURI())
                            && DROPPED.contains(childElement.getLocalName()))) {
                        element.removeChild(child);
                    } else {
                        clean(childElement);
                    }
                }
                case Node.PROCESSING_INSTRUCTION_NODE, Node.COMMENT_NODE -> element.removeChild(child);
                case Node.ENTITY_REFERENCE_NODE -> throw new Rejected("The SVG uses entities");
                default -> {
                    // Text and CDATA are kept (text of the logo, CSS checked above).
                }
            }
        }
    }

    private static void cleanAttributes(Element element) throws Rejected {
        NamedNodeMap attributes = element.getAttributes();
        List<Attr> drop = new ArrayList<>();
        for (int index = 0; index < attributes.getLength(); index++) {
            Attr attribute = (Attr) attributes.item(index);
            String namespace = attribute.getNamespaceURI();
            String local = attribute.getLocalName() == null ? attribute.getName() : attribute.getLocalName();
            String lower = local.toLowerCase(Locale.ROOT);
            String value = attribute.getValue() == null ? "" : attribute.getValue();
            if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(namespace)) {
                if (isEditorNamespace(value)) {
                    drop.add(attribute);
                }
                continue;
            }
            if (namespace != null && !XLINK_NS.equals(namespace) && !XML_NS.equals(namespace)) {
                // inkscape:*, sodipodi:*, i:* of Illustrator and the like: data of the editor, never drawn.
                drop.add(attribute);
                continue;
            }
            if (lower.startsWith("on")) {
                throw new Rejected("The SVG contains an event handler: " + local);
            }
            String compact = value.replaceAll("[\\s\\u0000-\\u001f]", "").toLowerCase(Locale.ROOT);
            if (compact.contains("javascript:") || compact.contains("vbscript:")) {
                throw new Rejected("The SVG contains a script address");
            }
            if ("href".equals(lower)) {
                boolean internal = value.trim().startsWith("#");
                boolean rasterImage = "image".equals(element.getLocalName())
                        && RASTER_DATA_URI.matcher(value.trim()).matches();
                if (!internal && !rasterImage) {
                    throw new Rejected("The SVG links to something outside the file");
                }
            }
            // Presentation attributes (fill, stroke, clip-path...) are CSS values too: same checks as a style.
            checkCss(value);
        }
        for (Attr attribute : drop) {
            element.removeAttributeNode(attribute);
        }
    }

    /**
     * Rejects active or loading CSS. CSS escapes ({@code \69mport}, {@code u\72l(}) would hide any keyword from a
     * text check, so a backslash is refused outright, as is any at-rule ({@code @import}, {@code @font-face}...),
     * {@code image-set()}, {@code image()}, {@code src()}, {@code element()} and the old expressions and bindings.
     */
    static void checkCss(String css) throws Rejected {
        if (css == null) {
            return;
        }
        if (css.indexOf('\\') >= 0) {
            throw new Rejected("The SVG contains CSS escapes");
        }
        if (css.indexOf('@') >= 0) {
            throw new Rejected("The SVG contains a CSS at-rule");
        }
        String compact = css.replaceAll("\\s", "").toLowerCase(Locale.ROOT);
        for (String active : ACTIVE_CSS) {
            if (compact.contains(active)) {
                throw new Rejected("The SVG contains active CSS");
            }
        }
        checkUrls(css);
    }

    /** Only references inside the file ({@code url(#id)}) are allowed. */
    private static void checkUrls(String value) throws Rejected {
        Matcher matcher = URL_FUNCTION.matcher(value);
        while (matcher.find()) {
            if (!matcher.group(1).startsWith("#")) {
                throw new Rejected("The SVG references something outside the file");
            }
        }
    }

    private static String href(Element element) {
        String href = element.getAttributeNS(XLINK_NS, "href");
        if (href == null || href.isEmpty()) {
            href = element.getAttribute("href");
        }
        return href == null || href.isEmpty() ? null : href;
    }

    private static boolean isEditorNamespace(String namespace) {
        if (namespace == null) {
            return false;
        }
        String value = namespace.toLowerCase(Locale.ROOT);
        return value.contains("inkscape") || value.contains("sodipodi") || value.contains("ns.adobe.com")
                || value.contains("purl.org/dc") || value.contains("creativecommons.org/ns")
                || value.contains("www.w3.org/1999/02/22-rdf-syntax-ns") || value.contains("sketch")
                || value.contains("figma") || value.contains("serif.com") || value.contains("vectornator")
                || value.contains("boxy-svg") || value.contains("graphic-designer") || value.contains("corel");
    }

    private static byte[] serialize(Document document) throws Rejected {
        try {
            TransformerFactory factory = TransformerFactory.newInstance();
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            Transformer transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            transformer.setOutputProperty(OutputKeys.INDENT, "no");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(document), new StreamResult(out));
            return out.toByteArray();
        } catch (TransformerException exception) {
            throw new Rejected("The SVG could not be written");
        }
    }
}
