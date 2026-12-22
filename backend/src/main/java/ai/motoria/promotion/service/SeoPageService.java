package ai.motoria.promotion.service;

import ai.motoria.common.port.BluebookSeoPort;
import ai.motoria.common.port.ListingSeoPort;
import ai.motoria.common.port.ListingSeoPort.SeoListing;
import ai.motoria.common.port.ListingSeoPort.SeoModelCount;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Pages for search engines (add-seo-portal): the portal is a single page application, so the web server sends search
 * robots here and they get plain HTML with the same public data people see: the listing, the landing pages per make,
 * model and province, the sitemap and robots.txt. Every value is escaped; JSON-LD strings are escaped for a script
 * block. Pages with no published listing answer 404 so that no empty page gets indexed.
 */
@ApplicationScoped
public class SeoPageService {

    static final int LIST_SIZE = 48;
    static final int SITEMAP_LISTINGS = 45_000;
    static final int DESCRIPTION_MAX = 158;

    /** Path segment of a make, a model or a province: lower case letters, digits and hyphens. */
    static final Pattern SEGMENT = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    static final Map<String, String> PROVINCE_SLUGS = new LinkedHashMap<>();

    static {
        for (String code : List.of("SAN_JOSE", "ALAJUELA", "CARTAGO", "HEREDIA", "GUANACASTE", "PUNTARENAS", "LIMON")) {
            PROVINCE_SLUGS.put(code.toLowerCase(Locale.ROOT).replace('_', '-'), code);
        }
    }

    private static final String VALUE = "Identidad verificada, placa revisada en el Registro Nacional, inspección con"
            + " IA, traspaso con notario y financiamiento con varios bancos.";

    @Inject
    ListingSeoPort listings;

    @Inject
    PromotionSettings settings;

    /** add-bluebook: the price guide, only what has enough sample. */
    @Inject
    BluebookSeoPort bluebook;

    /** A page and its HTTP status. */
    public record Page(int status, String html) {
    }

    // ---------- Listing ----------

    public Page listing(UUID listingId) {
        Optional<SeoListing> found = listings.published(listingId);
        if (found.isEmpty()) {
            return notFound();
        }
        SeoListing listing = found.get();
        String url = settings.listingUrl(listing.id());
        String price = SocialLabels.price(listing.price(), listing.currency());
        String title = listing.title() + " en venta · " + price + " | Motoria";
        String summary = joinNonBlank(" · ", price, year(listing), SocialLabels.kilometres(listing.mileage()),
                SocialLabels.transmission(listing.transmission()), SocialLabels.fuel(listing.fuel()),
                SocialLabels.province(listing.province()), SocialLabels.certification(listing.certification()));
        String description = truncate(summary + ". " + Objects.toString(listing.description(), ""));

        List<Crumb> crumbs = new ArrayList<>(List.of(new Crumb("Inicio", base() + "/"),
                new Crumb("Carros usados", base() + "/carros")));
        if (listing.makeKey() != null && listing.brand() != null) {
            crumbs.add(new Crumb(listing.brand(), makeUrl(listing.makeKey())));
            if (listing.modelKey() != null && listing.model() != null) {
                crumbs.add(new Crumb(listing.brand() + " " + listing.model(), modelUrl(listing.modelKey())));
            }
        }
        crumbs.add(new Crumb(listing.title(), url));

        StringBuilder body = new StringBuilder();
        body.append(breadcrumbHtml(crumbs));
        body.append("<h1>").append(escape(listing.title())).append("</h1>");
        body.append("<p class=\"price\">").append(escape(price)).append("</p>");
        body.append("<dl>");
        spec(body, "Marca", listing.brand());
        spec(body, "Modelo", listing.model());
        spec(body, "Año", year(listing));
        spec(body, "Kilometraje", SocialLabels.kilometres(listing.mileage()));
        spec(body, "Transmisión", SocialLabels.transmission(listing.transmission()));
        spec(body, "Combustible", SocialLabels.fuel(listing.fuel()));
        spec(body, "Provincia", SocialLabels.province(listing.province()));
        spec(body, "Certificación", SocialLabels.certification(listing.certification()));
        body.append("</dl>");
        if (listing.description() != null && !listing.description().isBlank()) {
            body.append("<h2>Descripción</h2><p>").append(escape(listing.description())).append("</p>");
        }
        String alt = listing.title();
        for (int i = 0; i < listing.photoUrls().size() && i < 12; i++) {
            body.append("<img src=\"").append(escape(listing.photoUrls().get(i))).append("\" alt=\"")
                    .append(escape(alt + " foto " + (i + 1))).append("\" loading=\"lazy\" width=\"640\">");
        }
        body.append("<p><a href=\"").append(escape(url)).append("\">Ver el anuncio en Motoria</a></p>");
        if (listing.makeKey() != null && listing.brand() != null) {
            body.append("<p><a href=\"").append(escape(makeUrl(listing.makeKey()))).append("\">Más ")
                    .append(escape(listing.brand())).append(" usados en Costa Rica</a></p>");
        }

        String image = listing.photoUrls().stream().filter(SeoPageService::isHttp).findFirst().orElse(null);
        String jsonLd = carJson(listing, url, description) + "," + breadcrumbJson(crumbs);
        return new Page(200, layout(title, description, url, image, "[" + jsonLd + "]", body.toString()));
    }

    // ---------- Landing pages ----------

    public Page hub() {
        List<SeoModelCount> models = listings.modelCounts();
        List<SeoListing> latest = listings.publishedList(null, null, null, LIST_SIZE);
        if (latest.isEmpty()) {
            return notFound();
        }
        long total = models.stream().mapToLong(SeoModelCount::listings).sum();
        String url = base() + "/carros";
        String title = "Carros usados en venta en Costa Rica | Motoria";
        String description = truncate("Carros usados en venta en Costa Rica con vendedores verificados. " + VALUE);
        List<Crumb> crumbs = List.of(new Crumb("Inicio", base() + "/"), new Crumb("Carros usados", url));

        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>Carros usados en venta en Costa Rica</h1>");
        body.append("<p>").append(Math.max(total, latest.size())).append(" carros publicados. ")
                .append(escape(VALUE)).append("</p>");
        body.append("<h2>Por marca</h2><ul>");
        makes(models).forEach((makeKey, row) -> body.append("<li><a href=\"").append(escape(makeUrl(makeKey)))
                .append("\">").append(escape(row.brand())).append(" usados</a> (").append(row.listings())
                .append(")</li>"));
        body.append("</ul>");
        provinceLinks(body);
        listingCards(body, "Recién publicados", latest);
        return new Page(200, layout(title, description, url, firstImage(latest),
                "[" + itemListJson(latest) + "," + breadcrumbJson(crumbs) + "]", body.toString()));
    }

    /**
     * /motos, /cuadraciclos (add-motos-cuadraciclos) and /casas-rodantes (add-casas-rodantes): the newest published
     * motorcycles, ATVs or RVs. The path segment is fixed by the resource; any other value is not found.
     */
    public Page section(String path) {
        Section section = SECTIONS.get(path);
        if (section == null) {
            return notFound();
        }
        List<SeoListing> latest = listings.publishedInCategories(List.of(section.category()), LIST_SIZE);
        if (latest.isEmpty()) {
            return notFound();
        }
        String url = base() + "/" + path;
        String title = section.heading() + " | Motoria";
        String description = truncate(section.heading() + " con vendedores verificados. " + VALUE);
        List<Crumb> crumbs = List.of(new Crumb("Inicio", base() + "/"), new Crumb(section.crumb(), url));

        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>").append(escape(section.heading())).append("</h1>");
        body.append("<p>").append(escape(VALUE)).append("</p>");
        listingCards(body, "Recién publicados", latest);
        return new Page(200, layout(title, description, url, firstImage(latest),
                "[" + itemListJson(latest) + "," + breadcrumbJson(crumbs) + "]", body.toString()));
    }

    /** Category landings of the portal that show cars (add-portadas-categorias); the SPA serves them. */
    static final List<String> CAR_LANDINGS = List.of("comerciales", "electricos", "suv-4x4");

    /** Paths of the vehicle sections that are not cars (add-motos-cuadraciclos). */
    public static final Map<String, Section> SECTIONS = Map.of(
            "motos", new Section("MOTORCYCLE", "Motos usadas", "Motos usadas en venta en Costa Rica"),
            "cuadraciclos", new Section("ATV", "Cuadraciclos usados", "Cuadraciclos y UTV usados en venta en Costa Rica"),
            // add-casas-rodantes
            "casas-rodantes", new Section("RV", "Casas rodantes y caravanas",
                    "Casas rodantes, campers y caravanas usadas en venta en Costa Rica"));

    public record Section(String category, String crumb, String heading) {
    }

    public Page make(String makeSegment) {
        if (!validSegment(makeSegment)) {
            return notFound();
        }
        String makeKey = makeSegment.toUpperCase(Locale.ROOT);
        List<SeoModelCount> models = listings.modelCounts().stream()
                .filter(row -> makeKey.equals(row.makeKey())).toList();
        List<SeoListing> cars = listings.publishedList(makeKey, null, null, LIST_SIZE);
        if (models.isEmpty() || cars.isEmpty()) {
            return notFound();
        }
        String brand = makes(models).get(makeKey).brand();
        long total = models.stream().mapToLong(SeoModelCount::listings).sum();
        String url = makeUrl(makeKey);
        String title = brand + " usados en venta en Costa Rica | Motoria";
        String description = truncate(total + " " + brand + " usados en venta en Costa Rica. " + VALUE);
        List<Crumb> crumbs = List.of(new Crumb("Inicio", base() + "/"), new Crumb("Carros usados", base() + "/carros"),
                new Crumb(brand, url));

        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>").append(escape(brand)).append(" usados en venta en Costa Rica</h1>");
        body.append("<p>").append(total).append(' ').append(escape(brand)).append(" publicados en Motoria. ")
                .append(escape(VALUE)).append("</p>");
        body.append("<h2>Modelos</h2><ul>");
        for (SeoModelCount row : models) {
            body.append("<li><a href=\"").append(escape(modelUrl(row.modelKey()))).append("\">")
                    .append(escape(brand + " " + row.model())).append("</a> (").append(row.listings()).append(")</li>");
        }
        body.append("</ul>");
        listingCards(body, brand + " en venta", cars);
        return new Page(200, layout(title, description, url, firstImage(cars),
                "[" + itemListJson(cars) + "," + breadcrumbJson(crumbs) + "]", body.toString()));
    }

    public Page model(String makeSegment, String modelSegment) {
        if (!validSegment(makeSegment) || !validSegment(modelSegment)) {
            return notFound();
        }
        String makeKey = makeSegment.toUpperCase(Locale.ROOT);
        String modelKey = makeKey + "." + modelSegment.toUpperCase(Locale.ROOT);
        Optional<SeoModelCount> row = listings.modelCounts().stream()
                .filter(candidate -> modelKey.equals(candidate.modelKey())).findFirst();
        List<SeoListing> cars = listings.publishedList(makeKey, modelKey, null, LIST_SIZE);
        if (row.isEmpty() || cars.isEmpty()) {
            return notFound();
        }
        String name = row.get().brand() + " " + row.get().model();
        String url = modelUrl(modelKey);
        String title = name + " usados en venta en Costa Rica | Motoria";
        String description = truncate(row.get().listings() + " " + name + " usados en venta en Costa Rica"
                + priceRange(cars) + ". " + VALUE);
        List<Crumb> crumbs = List.of(new Crumb("Inicio", base() + "/"), new Crumb("Carros usados", base() + "/carros"),
                new Crumb(row.get().brand(), makeUrl(makeKey)), new Crumb(name, url));

        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>").append(escape(name)).append(" usados en venta en Costa Rica</h1>");
        body.append("<p>").append(row.get().listings()).append(' ').append(escape(name)).append(" publicados")
                .append(escape(priceRange(cars))).append(". ").append(escape(VALUE)).append("</p>");
        body.append(marketFigures(cars));
        listingCards(body, name + " en venta", cars);
        body.append("<p><a href=\"").append(escape(makeUrl(makeKey))).append("\">Todos los ")
                .append(escape(row.get().brand())).append(" usados</a></p>");
        return new Page(200, layout(title, description, url, firstImage(cars),
                "[" + itemListJson(cars) + "," + breadcrumbJson(crumbs) + "]", body.toString()));
    }

    public Page province(String provinceSegment) {
        String code = provinceSegment == null ? null : PROVINCE_SLUGS.get(provinceSegment);
        if (code == null) {
            return notFound();
        }
        List<SeoListing> cars = listings.publishedList(null, null, code, LIST_SIZE);
        if (cars.isEmpty()) {
            return notFound();
        }
        long total = listings.provinceCounts().stream().filter(row -> code.equals(row.province()))
                .mapToLong(ListingSeoPort.SeoProvinceCount::listings).sum();
        String name = SocialLabels.province(code);
        String url = provinceUrl(code);
        String title = "Carros usados en venta en " + name + " | Motoria";
        String description = truncate(total + " carros usados en venta en " + name + ", Costa Rica. " + VALUE);
        List<Crumb> crumbs = List.of(new Crumb("Inicio", base() + "/"), new Crumb("Carros usados", base() + "/carros"),
                new Crumb(name, url));

        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>Carros usados en venta en ").append(escape(name)).append("</h1>");
        body.append("<p>").append(total).append(" carros publicados en ").append(escape(name)).append(". ")
                .append(escape(VALUE)).append("</p>");
        listingCards(body, "En venta en " + name, cars);
        provinceLinks(body);
        return new Page(200, layout(title, description, url, firstImage(cars),
                "[" + itemListJson(cars) + "," + breadcrumbJson(crumbs) + "]", body.toString()));
    }

    // ---------- Guía de precios (add-bluebook) ----------

    static final String GUIDE_PATH = "/guia-de-precios";
    static final String GUIDE_NOTE = "Referencia basada en anuncios publicados en Motoria. No es un avalúo.";

    /** /guia-de-precios: the tool people use, and the models that have enough listings for a figure. */
    public Page guideHub() {
        String url = base() + GUIDE_PATH;
        String title = "¿Cuánto vale su carro? Guía de precios de carros usados en Costa Rica | Motoria";
        String description = truncate("Guía de precios de carros usados en Costa Rica: precio promedio, rango y"
                + " kilometraje típico por marca, modelo y año. " + GUIDE_NOTE);
        List<Crumb> crumbs = List.of(new Crumb("Inicio", base() + "/"), new Crumb("Guía de precios", url));
        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>¿Cuánto vale su carro?</h1><p>Precio promedio, rango de precios y kilometraje típico de los")
                .append(" carros usados en Costa Rica, por marca, modelo y año. ").append(escape(GUIDE_NOTE))
                .append("</p>");
        List<BluebookSeoPort.GuideEntry> models = bluebook.indexable().stream()
                .filter(entry -> entry.modelYear() == 0).toList();
        if (!models.isEmpty()) {
            body.append("<h2>Modelos con precios de referencia</h2><ul>");
            for (BluebookSeoPort.GuideEntry entry : models) {
                body.append("<li><a href=\"").append(escape(guideUrl(entry.modelKey(), 0))).append("\">Precio del ")
                        .append(escape(entry.brand() + " " + entry.model())).append(" usado</a></li>");
            }
            body.append("</ul>");
        }
        return new Page(200, layout(title, description, url, null, "[" + breadcrumbJson(crumbs) + "]",
                body.toString()));
    }

    /**
     * /guia-de-precios/{make}/{model} and /guia-de-precios/{make}/{model}/{year}: the figures of the model or of one
     * year. Below the minimum sample the page does not exist (404), so no page without figures is indexed.
     */
    public Page guide(String makeSegment, String modelSegment, String yearSegment) {
        if (!validSegment(makeSegment) || !validSegment(modelSegment)
                || (yearSegment != null && !yearSegment.matches("(19|20)[0-9]{2}"))) {
            return notFound();
        }
        String makeKey = makeSegment.toUpperCase(Locale.ROOT);
        String modelKey = makeKey + "." + modelSegment.toUpperCase(Locale.ROOT);
        Integer year = yearSegment == null ? null : Integer.valueOf(yearSegment);
        Optional<BluebookSeoPort.GuideFigures> found = bluebook.figures(makeKey, modelKey, year);
        if (found.isEmpty()) {
            return notFound();
        }
        BluebookSeoPort.GuideFigures figures = found.get();
        String name = figures.brand() + " " + figures.model() + (year == null ? "" : " " + year);
        String url = guideUrl(modelKey, year == null ? 0 : year);
        String range = SocialLabels.price(figures.low(), "CRC") + " a " + SocialLabels.price(figures.high(), "CRC");
        String title = "Precio del " + name + " usado en Costa Rica | Guía de precios Motoria";
        String description = truncate("¿Cuánto vale un " + name + " usado en Costa Rica? Precio promedio "
                + SocialLabels.price(figures.average(), "CRC") + ", rango de " + range + ", según "
                + figures.listings() + " anuncios publicados en Motoria. No es un avalúo.");
        List<Crumb> crumbs = new ArrayList<>(List.of(new Crumb("Inicio", base() + "/"),
                new Crumb("Guía de precios", base() + GUIDE_PATH)));
        if (year != null) {
            crumbs.add(new Crumb(figures.brand() + " " + figures.model(), guideUrl(modelKey, 0)));
        }
        crumbs.add(new Crumb(name, url));

        StringBuilder body = new StringBuilder(breadcrumbHtml(crumbs));
        body.append("<h1>¿Cuánto vale un ").append(escape(name)).append(" usado en Costa Rica?</h1><dl>");
        spec(body, "Precio promedio", SocialLabels.price(figures.average(), "CRC"));
        spec(body, "Precio mediano", SocialLabels.price(figures.median(), "CRC"));
        spec(body, "Rango de precios (la mayoría de los anuncios)", range);
        spec(body, "Kilometraje típico", SocialLabels.kilometres(figures.mileageMedian()));
        spec(body, "Anuncios usados", String.valueOf(figures.listings()));
        body.append("</dl><p>").append(escape(GUIDE_NOTE)).append(" Los precios están en colones; los anuncios en")
                .append(" dólares se convierten con el tipo de cambio de referencia del BCCR.</p>");
        body.append("<p><a href=\"").append(escape(modelUrl(modelKey))).append("\">Ver ")
                .append(escape(figures.brand() + " " + figures.model())).append(" usados en venta</a></p>");
        if (year == null) {
            List<BluebookSeoPort.GuideEntry> years = bluebook.indexable().stream()
                    .filter(entry -> modelKey.equals(entry.modelKey()) && entry.modelYear() != 0).toList();
            if (!years.isEmpty()) {
                body.append("<h2>Por año</h2><ul>");
                for (BluebookSeoPort.GuideEntry entry : years) {
                    body.append("<li><a href=\"").append(escape(guideUrl(modelKey, entry.modelYear())))
                            .append("\">").append(escape(name + " " + entry.modelYear())).append("</a></li>");
                }
                body.append("</ul>");
            }
        }
        body.append("<p><a href=\"").append(escape(base() + GUIDE_PATH))
                .append("\">Consultar otro modelo en la guía de precios</a></p>");
        return new Page(200, layout(title, description, url, null, "[" + breadcrumbJson(crumbs) + "]",
                body.toString()));
    }

    /** @param year 0 for the page of the whole model */
    String guideUrl(String modelKey, int year) {
        int dot = modelKey.indexOf('.');
        String make = dot < 0 ? modelKey : modelKey.substring(0, dot);
        String model = dot < 0 ? "" : modelKey.substring(dot + 1);
        return base() + GUIDE_PATH + "/" + make.toLowerCase(Locale.ROOT) + "/" + model.toLowerCase(Locale.ROOT)
                + (year == 0 ? "" : "/" + year);
    }

    // ---------- Sitemap and robots.txt ----------

    public String sitemap() {
        StringBuilder xml = new StringBuilder(64 * 1024);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        url(xml, base() + "/", null, "daily");
        List<SeoModelCount> models = listings.modelCounts();
        if (!models.isEmpty()) {
            url(xml, base() + "/carros", null, "daily");
            // add-portadas-categorias: portadas del portal que filtran carros (comerciales, eléctricos, SUV y 4x4).
            // Son vitrinas con buscador propio; se anuncian mientras haya carros publicados.
            CAR_LANDINGS.forEach(path -> url(xml, base() + "/" + path, null, "daily"));
        }
        SECTIONS.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .filter(entry -> !listings.publishedInCategories(List.of(entry.getValue().category()), 1).isEmpty())
                .forEach(entry -> url(xml, base() + "/" + entry.getKey(), null, "daily"));
        makes(models).keySet().forEach(makeKey -> url(xml, makeUrl(makeKey), null, "daily"));
        models.forEach(row -> url(xml, modelUrl(row.modelKey()), null, "daily"));
        listings.provinceCounts().stream().filter(row -> row.listings() > 0 && PROVINCE_SLUGS.containsValue(row.province()))
                .forEach(row -> url(xml, provinceUrl(row.province()), null, "daily"));
        // add-bluebook: the guide and its pages per model and year, only with enough sample.
        url(xml, base() + GUIDE_PATH, null, "weekly");
        for (BluebookSeoPort.GuideEntry entry : bluebook.indexable()) {
            url(xml, guideUrl(entry.modelKey(), entry.modelYear()), entry.snapshotDate() == null ? null
                    : DateTimeFormatter.ISO_LOCAL_DATE.format(entry.snapshotDate()), "weekly");
        }
        for (ListingSeoPort.SeoSitemapEntry entry : listings.sitemapEntries(SITEMAP_LISTINGS)) {
            url(xml, settings.listingUrl(entry.id()), entry.updatedAt() == null ? null
                    : DateTimeFormatter.ISO_LOCAL_DATE.format(entry.updatedAt().atOffset(ZoneOffset.UTC)), "weekly");
        }
        return xml.append("</urlset>\n").toString();
    }

    /** Private areas stay out of the index; the API is never crawled. */
    public String robots() {
        return """
                User-agent: *
                Allow: /
                Disallow: /api/
                Disallow: /callback
                Disallow: /search?
                Disallow: /my-listings
                Disallow: /sell
                Disallow: /profile
                Disallow: /identity
                Disallow: /consents
                Disallow: /notifications
                Disallow: /favorites
                Disallow: /alerts
                Disallow: /referrals
                Disallow: /dealer/
                Disallow: /payments/
                Disallow: /assistant
                Disallow: /availability/
                Disallow: /inspections/
                Disallow: /partner
                Disallow: /notary
                Disallow: /bank
                Disallow: /credit/
                Disallow: /appointments
                Disallow: /listings/*/certification
                Disallow: /mis-verificaciones
                Disallow: /informe/
                Allow: /partners/apply

                Sitemap: %s/sitemap.xml
                """.formatted(base());
    }

    // ---------- Building blocks ----------

    record Crumb(String name, String url) {
    }

    private Page notFound() {
        String body = "<h1>Esta página no está disponible</h1><p>El anuncio pudo venderse o ya no está publicado.</p>"
                + "<p><a href=\"" + escape(base() + "/carros") + "\">Ver carros usados en venta en Costa Rica</a></p>";
        return new Page(404, layout("Página no disponible | Motoria", "Carros usados en venta en Costa Rica.",
                null, null, null, body));
    }

    private String layout(String title, String description, String canonical, String image, String jsonLd,
                          String body) {
        StringBuilder page = new StringBuilder(8 * 1024);
        page.append("<!DOCTYPE html>\n<html lang=\"es-CR\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .append("<title>").append(escape(title)).append("</title>")
                .append("<meta name=\"description\" content=\"").append(escape(description)).append("\">");
        if (canonical == null) {
            page.append("<meta name=\"robots\" content=\"noindex\">");
        } else {
            page.append("<link rel=\"canonical\" href=\"").append(escape(canonical)).append("\">")
                    .append("<meta property=\"og:url\" content=\"").append(escape(canonical)).append("\">");
        }
        page.append("<meta property=\"og:site_name\" content=\"Motoria\">")
                .append("<meta property=\"og:type\" content=\"website\">")
                .append("<meta property=\"og:locale\" content=\"es_CR\">")
                .append("<meta property=\"og:title\" content=\"").append(escape(title)).append("\">")
                .append("<meta property=\"og:description\" content=\"").append(escape(description)).append("\">");
        if (image != null) {
            page.append("<meta property=\"og:image\" content=\"").append(escape(image)).append("\">")
                    .append("<meta name=\"twitter:card\" content=\"summary_large_image\">");
        }
        if (jsonLd != null) {
            page.append("<script type=\"application/ld+json\">").append(jsonLd).append("</script>");
        }
        page.append("<style>body{font-family:system-ui,sans-serif;max-width:960px;margin:0 auto;padding:16px;")
                .append("color:#1d2433}a{color:#1f3a5f}img{max-width:100%;height:auto;border-radius:8px}")
                .append(".cards{list-style:none;padding:0;display:grid;gap:16px;")
                .append("grid-template-columns:repeat(auto-fill,minmax(220px,1fr))}.price{font-weight:700}")
                .append("dl{display:grid;grid-template-columns:max-content 1fr;gap:4px 16px}dt{font-weight:600}</style>")
                .append("</head><body><header><a href=\"").append(escape(base() + "/")).append("\">Motoria</a>")
                .append(" · <a href=\"").append(escape(base() + "/carros")).append("\">Carros usados</a></header><main>")
                .append(body)
                .append("</main><footer><p>Motoria: compra y venta de carros usados con verificación en Costa Rica.</p>")
                .append("</footer></body></html>\n");
        return page.toString();
    }

    private void listingCards(StringBuilder body, String heading, List<SeoListing> cars) {
        body.append("<h2>").append(escape(heading)).append("</h2><ul class=\"cards\">");
        for (SeoListing car : cars) {
            String url = settings.listingUrl(car.id());
            body.append("<li><a href=\"").append(escape(url)).append("\">");
            car.photoUrls().stream().filter(SeoPageService::isHttp).findFirst().ifPresent(photo ->
                    body.append("<img src=\"").append(escape(photo)).append("\" alt=\"").append(escape(car.title()))
                            .append("\" loading=\"lazy\" width=\"320\">"));
            body.append("<strong>").append(escape(car.title())).append("</strong></a><br>")
                    .append("<span class=\"price\">").append(escape(SocialLabels.price(car.price(), car.currency())))
                    .append("</span> · ").append(escape(joinNonBlank(" · ", year(car),
                            SocialLabels.kilometres(car.mileage()), SocialLabels.province(car.province()))))
                    .append("</li>");
        }
        body.append("</ul>");
    }

    private void provinceLinks(StringBuilder body) {
        List<ListingSeoPort.SeoProvinceCount> provinces = listings.provinceCounts().stream()
                .filter(row -> row.listings() > 0 && PROVINCE_SLUGS.containsValue(row.province())).toList();
        if (provinces.isEmpty()) {
            return;
        }
        body.append("<h2>Por provincia</h2><ul>");
        for (ListingSeoPort.SeoProvinceCount row : provinces) {
            body.append("<li><a href=\"").append(escape(provinceUrl(row.province()))).append("\">Carros usados en ")
                    .append(escape(SocialLabels.province(row.province()))).append("</a> (").append(row.listings())
                    .append(")</li>");
        }
        body.append("</ul>");
    }

    private static String breadcrumbHtml(List<Crumb> crumbs) {
        return "<nav aria-label=\"Ruta\">" + crumbs.stream()
                .map(crumb -> "<a href=\"" + escape(crumb.url()) + "\">" + escape(crumb.name()) + "</a>")
                .collect(Collectors.joining(" › ")) + "</nav>";
    }

    private static void spec(StringBuilder body, String label, String value) {
        if (value != null && !value.isBlank()) {
            body.append("<dt>").append(escape(label)).append("</dt><dd>").append(escape(value)).append("</dd>");
        }
    }

    /** Make keys in order of listings, with the first row of each (its brand and total). */
    private static Map<String, SeoModelCount> makes(List<SeoModelCount> models) {
        Map<String, SeoModelCount> makes = new LinkedHashMap<>();
        Map<String, Long> totals = new LinkedHashMap<>();
        for (SeoModelCount row : models) {
            makes.putIfAbsent(row.makeKey(), row);
            totals.merge(row.makeKey(), row.listings(), Long::sum);
        }
        Map<String, SeoModelCount> ordered = new LinkedHashMap<>();
        totals.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> {
                    SeoModelCount first = makes.get(entry.getKey());
                    ordered.put(entry.getKey(), new SeoModelCount(first.makeKey(), null, first.brand(), null,
                            entry.getValue()));
                });
        return ordered;
    }

    /**
     * add-informe-vehiculo: average price, price range and average mileage of the listings of the page, each with the
     * number of listings it used. Only Motoria's own published listings; prices only of the listings in colones (no
     * conversion here). Empty when fewer than two listings have the datum.
     */
    static String marketFigures(List<SeoListing> cars) {
        List<BigDecimal> prices = cars.stream()
                .filter(car -> "CRC".equals(car.currency()) && car.price() != null && car.price().signum() > 0)
                .map(SeoListing::price).toList();
        List<Integer> mileages = cars.stream().map(SeoListing::mileage)
                .filter(mileage -> mileage != null && mileage >= 0).toList();
        StringBuilder figures = new StringBuilder();
        if (prices.size() >= 2) {
            BigDecimal sum = prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal average = sum.divide(BigDecimal.valueOf(prices.size()), 0, java.math.RoundingMode.HALF_UP);
            BigDecimal min = prices.stream().min(BigDecimal::compareTo).orElseThrow();
            BigDecimal max = prices.stream().max(BigDecimal::compareTo).orElseThrow();
            figures.append("<li>Precio promedio: <strong>").append(escape(SocialLabels.price(average, "CRC")))
                    .append("</strong></li><li>Rango de precios: <strong>")
                    .append(escape(SocialLabels.price(min, "CRC"))).append(" a ")
                    .append(escape(SocialLabels.price(max, "CRC"))).append("</strong> (")
                    .append(prices.size()).append(" anuncios en colones)</li>");
        }
        if (mileages.size() >= 2) {
            long average = Math.round(mileages.stream().mapToInt(Integer::intValue).average().orElse(0));
            figures.append("<li>Kilometraje promedio: <strong>")
                    .append(escape(SocialLabels.kilometres((int) average))).append("</strong> (")
                    .append(mileages.size()).append(" anuncios)</li>");
        }
        if (figures.isEmpty()) {
            return "";
        }
        return "<h2>Cifras de los anuncios publicados en Motoria</h2><ul>" + figures
                + "</ul><p>Calculado solo con anuncios publicados en Motoria. Es una referencia, no un avalúo.</p>";
    }

    private String priceRange(List<SeoListing> cars) {
        List<SeoListing> colones = cars.stream().filter(car -> "CRC".equals(car.currency()) && car.price() != null)
                .toList();
        List<SeoListing> sample = colones.size() >= cars.size() / 2 && !colones.isEmpty() ? colones
                : cars.stream().filter(car -> car.price() != null && car.currency() != null
                        && car.currency().equals(cars.get(0).currency())).toList();
        if (sample.size() < 2) {
            return "";
        }
        BigDecimal min = sample.stream().map(SeoListing::price).min(BigDecimal::compareTo).orElseThrow();
        BigDecimal max = sample.stream().map(SeoListing::price).max(BigDecimal::compareTo).orElseThrow();
        if (min.compareTo(max) == 0) {
            return "";
        }
        String currency = sample.get(0).currency();
        return ", desde " + SocialLabels.price(min, currency) + " hasta " + SocialLabels.price(max, currency);
    }

    private String carJson(SeoListing listing, String url, String description) {
        Json json = new Json().field("@context", "https://schema.org").field("@type", "Car")
                .field("name", listing.title()).field("description", description).field("url", url);
        if (listing.brand() != null) {
            json.raw("brand", new Json().field("@type", "Brand").field("name", listing.brand()).build());
        }
        json.field("model", listing.model());
        if (listing.modelYear() != null) {
            json.field("vehicleModelDate", String.valueOf(listing.modelYear()));
        }
        if (listing.mileage() != null) {
            json.raw("mileageFromOdometer", new Json().field("@type", "QuantitativeValue")
                    .raw("value", String.valueOf(listing.mileage())).field("unitCode", "KMT").build());
        }
        json.field("vehicleTransmission", SocialLabels.transmission(listing.transmission()));
        json.field("fuelType", SocialLabels.fuel(listing.fuel()));
        json.field("itemCondition", "https://schema.org/UsedCondition");
        List<String> images = listing.photoUrls().stream().filter(SeoPageService::isHttp).limit(8).toList();
        if (!images.isEmpty()) {
            json.raw("image", "[" + images.stream().map(Json::quote).collect(Collectors.joining(",")) + "]");
        }
        if (listing.price() != null && listing.currency() != null) {
            json.raw("offers", new Json().field("@type", "Offer")
                    .field("price", listing.price().stripTrailingZeros().toPlainString())
                    .field("priceCurrency", listing.currency())
                    .field("availability", "https://schema.org/InStock")
                    .field("itemCondition", "https://schema.org/UsedCondition")
                    .field("url", url).build());
        }
        return json.build();
    }

    private String itemListJson(List<SeoListing> cars) {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < cars.size(); i++) {
            items.add(new Json().field("@type", "ListItem").raw("position", String.valueOf(i + 1))
                    .field("url", settings.listingUrl(cars.get(i).id())).field("name", cars.get(i).title()).build());
        }
        return new Json().field("@context", "https://schema.org").field("@type", "ItemList")
                .raw("itemListElement", "[" + String.join(",", items) + "]").build();
    }

    private static String breadcrumbJson(List<Crumb> crumbs) {
        List<String> items = new ArrayList<>();
        for (int i = 0; i < crumbs.size(); i++) {
            items.add(new Json().field("@type", "ListItem").raw("position", String.valueOf(i + 1))
                    .field("name", crumbs.get(i).name()).field("item", crumbs.get(i).url()).build());
        }
        return new Json().field("@context", "https://schema.org").field("@type", "BreadcrumbList")
                .raw("itemListElement", "[" + String.join(",", items) + "]").build();
    }

    private static void url(StringBuilder xml, String loc, String lastmod, String changefreq) {
        xml.append("  <url><loc>").append(escape(loc)).append("</loc>");
        if (lastmod != null) {
            xml.append("<lastmod>").append(lastmod).append("</lastmod>");
        }
        xml.append("<changefreq>").append(changefreq).append("</changefreq></url>\n");
    }

    private String base() {
        return settings.portalBaseUrl();
    }

    String makeUrl(String makeKey) {
        return base() + "/carros/" + makeKey.toLowerCase(Locale.ROOT);
    }

    String modelUrl(String modelKey) {
        int dot = modelKey.indexOf('.');
        String make = dot < 0 ? modelKey : modelKey.substring(0, dot);
        String model = dot < 0 ? "" : modelKey.substring(dot + 1);
        return base() + "/carros/" + make.toLowerCase(Locale.ROOT) + "/" + model.toLowerCase(Locale.ROOT);
    }

    String provinceUrl(String provinceCode) {
        return base() + "/carros/provincia/" + provinceCode.toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static boolean validSegment(String segment) {
        return segment != null && segment.length() <= 120 && SEGMENT.matcher(segment).matches();
    }

    private static String firstImage(List<SeoListing> cars) {
        return cars.stream().flatMap(car -> car.photoUrls().stream()).filter(SeoPageService::isHttp).findFirst()
                .orElse(null);
    }

    private static boolean isHttp(String url) {
        return url != null && (url.startsWith("https://") || url.startsWith("http://"));
    }

    private static String year(SeoListing listing) {
        return listing.modelYear() == null ? null : String.valueOf(listing.modelYear());
    }

    private static String joinNonBlank(String separator, String... values) {
        return Stream.of(values).filter(value -> value != null && !value.isBlank())
                .collect(Collectors.joining(separator));
    }

    static String truncate(String text) {
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= DESCRIPTION_MAX) {
            return clean;
        }
        int cut = clean.lastIndexOf(' ', DESCRIPTION_MAX - 1);
        return clean.substring(0, cut > 80 ? cut : DESCRIPTION_MAX - 1) + "…";
    }

    static String escape(String value) {
        return SharePageService.escape(value);
    }

    /** Minimal JSON object writer for JSON-LD: strings escaped, including the characters that could close a script. */
    static final class Json {
        private final List<String> members = new ArrayList<>();

        Json field(String name, String value) {
            if (value != null && !value.isBlank()) {
                members.add(quote(name) + ":" + quote(value));
            }
            return this;
        }

        Json raw(String name, String json) {
            members.add(quote(name) + ":" + json);
            return this;
        }

        String build() {
            return "{" + String.join(",", members) + "}";
        }

        static String quote(String value) {
            StringBuilder out = new StringBuilder(value.length() + 8).append('"');
            for (char c : value.toCharArray()) {
                switch (c) {
                    case '"' -> out.append("\\\"");
                    case '\\' -> out.append("\\\\");
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    case '<' -> out.append("\\u003c");
                    case '>' -> out.append("\\u003e");
                    case '&' -> out.append("\\u0026");
                    case ' ' -> out.append("\\u2028");
                    case ' ' -> out.append("\\u2029");
                    default -> {
                        if (c < 0x20) {
                            out.append(String.format("\\u%04x", (int) c));
                        } else {
                            out.append(c);
                        }
                    }
                }
            }
            return out.append('"').toString();
        }
    }
}
