package ai.motoria.promotion.service;

import ai.motoria.common.port.ListingSeoPort;
import ai.motoria.common.port.ListingSeoPort.SeoListing;
import ai.motoria.common.port.ListingSeoPort.SeoModelCount;
import ai.motoria.common.port.ListingSeoPort.SeoProvinceCount;
import ai.motoria.common.port.ListingSeoPort.SeoSitemapEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-seo-portal: pages for search engines with the public data of published listings, structured data, landing pages
 * per make, model and province, 404 for empty pages, sitemap and robots.txt.
 */
class SeoPageServiceTest {

    private final ListingSeoPort port = mock(ListingSeoPort.class);
    private final ai.motoria.common.port.BluebookSeoPort bluebook = mock(ai.motoria.common.port.BluebookSeoPort.class);
    private SeoPageService service;

    @BeforeEach
    void setUp() {
        service = new SeoPageService();
        service.listings = port;
        service.settings = PromotionFixtures.settings();
        service.bluebook = bluebook;
    }

    private static SeoListing hilux(UUID id, String description) {
        return new SeoListing(id, "Toyota Hilux 2018", description, "Toyota", "Hilux", "TOYOTA", "TOYOTA.HILUX", 2018,
                85000, new BigDecimal("18500000.00"), "CRC", "HEREDIA", "MANUAL", "DIESEL", "AI_INSPECTED",
                Instant.parse("2026-12-01T10:00:00Z"), List.of("https://cdn.motoria.test/public/front.jpg"));
    }

    @Test
    void theListingPageHasTitleCanonicalStructuredDataAndBreadcrumbs() {
        UUID id = UUID.randomUUID();
        when(port.published(id)).thenReturn(Optional.of(hilux(id, "Un dueño, mantenimiento en agencia.")));

        SeoPageService.Page page = service.listing(id);

        assertEquals(200, page.status());
        String html = page.html();
        assertTrue(html.contains("<title>Toyota Hilux 2018 en venta · ₡18 500 000 | Motoria</title>"));
        assertTrue(html.contains("<link rel=\"canonical\" href=\"https://motoriacr.com/listings/" + id + "\">"));
        assertTrue(html.contains("<h1>Toyota Hilux 2018</h1>"));
        assertTrue(html.contains("\"@type\":\"Car\""));
        assertTrue(html.contains("\"price\":\"18500000\""));
        assertTrue(html.contains("\"priceCurrency\":\"CRC\""));
        assertTrue(html.contains("\"unitCode\":\"KMT\""));
        assertTrue(html.contains("\"@type\":\"BreadcrumbList\""));
        assertTrue(html.contains("href=\"https://motoriacr.com/carros/toyota/hilux\""));
        assertTrue(html.contains("Inspeccionado con IA"));
        assertFalse(html.contains("noindex"));
    }

    @Test
    void sellerTextCannotBreakTheHtmlNorTheJsonLd() {
        UUID id = UUID.randomUUID();
        when(port.published(id)).thenReturn(Optional.of(hilux(id, "</script><script>alert(1)</script>\"")));

        String html = service.listing(id).html();

        assertFalse(html.contains("<script>alert"));
        assertTrue(html.contains("\\u003c/script\\u003e"));
        assertTrue(html.contains("&lt;/script&gt;"));
    }

    @Test
    void anUnpublishedListingIsNotFoundAndNotIndexed() {
        UUID id = UUID.randomUUID();
        when(port.published(id)).thenReturn(Optional.empty());

        SeoPageService.Page page = service.listing(id);

        assertEquals(404, page.status());
        assertTrue(page.html().contains("<meta name=\"robots\" content=\"noindex\">"));
    }

    @Test
    void theModelPageListsTheCarsOfThatModel() {
        UUID id = UUID.randomUUID();
        when(port.modelCounts()).thenReturn(List.of(new SeoModelCount("TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", 3)));
        when(port.publishedList("TOYOTA", "TOYOTA.HILUX", null, SeoPageService.LIST_SIZE))
                .thenReturn(List.of(hilux(id, "")));

        SeoPageService.Page page = service.model("toyota", "hilux");

        assertEquals(200, page.status());
        assertTrue(page.html().contains("<h1>Toyota Hilux usados en venta en Costa Rica</h1>"));
        assertTrue(page.html().contains("\"@type\":\"ItemList\""));
        assertTrue(page.html().contains("https://motoriacr.com/listings/" + id));
        assertTrue(page.html().contains("<link rel=\"canonical\" href=\"https://motoriacr.com/carros/toyota/hilux\">"));
    }

    @Test
    void theMakePageLinksEveryModel() {
        when(port.modelCounts()).thenReturn(List.of(
                new SeoModelCount("TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", 3),
                new SeoModelCount("TOYOTA", "TOYOTA.RAV4", "Toyota", "RAV4", 2),
                new SeoModelCount("MAZDA", "MAZDA.CX-5", "Mazda", "CX-5", 1)));
        when(port.publishedList("TOYOTA", null, null, SeoPageService.LIST_SIZE))
                .thenReturn(List.of(hilux(UUID.randomUUID(), "")));

        String html = service.make("toyota").html();

        assertTrue(html.contains("5 Toyota publicados"));
        assertTrue(html.contains("href=\"https://motoriacr.com/carros/toyota/rav4\""));
        assertFalse(html.contains("cx-5"));
    }

    @Test
    void theMotorcycleSectionListsOnlyMotorcyclesAndIsInTheSitemap() {
        UUID id = UUID.randomUUID();
        when(port.publishedInCategories(List.of("MOTORCYCLE"), SeoPageService.LIST_SIZE))
                .thenReturn(List.of(hilux(id, "")));
        when(port.publishedInCategories(List.of("MOTORCYCLE"), 1)).thenReturn(List.of(hilux(id, "")));

        SeoPageService.Page page = service.section("motos");

        assertEquals(200, page.status());
        assertTrue(page.html().contains("<h1>Motos usadas en venta en Costa Rica</h1>"));
        assertTrue(page.html().contains("<link rel=\"canonical\" href=\"https://motoriacr.com/motos\">"));
        assertTrue(service.sitemap().contains("<loc>https://motoriacr.com/motos</loc>"));
        assertFalse(service.sitemap().contains("/cuadraciclos"));
        assertEquals(404, service.section("cuadraciclos").status());
        assertEquals(404, service.section("../etc").status());
    }

    @Test
    void theRvSectionListsOnlyRvsAndIsInTheSitemap() {
        // add-casas-rodantes
        UUID id = UUID.randomUUID();
        when(port.publishedInCategories(List.of("RV"), SeoPageService.LIST_SIZE)).thenReturn(List.of(hilux(id, "")));
        when(port.publishedInCategories(List.of("RV"), 1)).thenReturn(List.of(hilux(id, "")));

        SeoPageService.Page page = service.section("casas-rodantes");

        assertEquals(200, page.status());
        assertTrue(page.html().contains("<h1>Casas rodantes, campers y caravanas usadas en venta en Costa Rica</h1>"));
        assertTrue(page.html().contains("<link rel=\"canonical\" href=\"https://motoriacr.com/casas-rodantes\">"));
        assertTrue(service.sitemap().contains("<loc>https://motoriacr.com/casas-rodantes</loc>"));
        assertFalse(service.sitemap().contains("/motos"));
    }

    @Test
    void carLandingsAreInTheSitemapOnlyWhileThereAreCars() {
        // add-portadas-categorias: /comerciales, /electricos y /suv-4x4
        when(port.modelCounts()).thenReturn(List.of());
        String empty = service.sitemap();
        assertFalse(empty.contains("/comerciales"));
        assertFalse(empty.contains("/suv-4x4"));

        when(port.modelCounts()).thenReturn(List.of(new SeoModelCount("TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", 3)));
        String withCars = service.sitemap();
        assertTrue(withCars.contains("<loc>https://motoriacr.com/comerciales</loc>"));
        assertTrue(withCars.contains("<loc>https://motoriacr.com/electricos</loc>"));
        assertTrue(withCars.contains("<loc>https://motoriacr.com/suv-4x4</loc>"));
    }

    @Test
    void emptyOrInvalidLandingPagesAreNotFound() {
        when(port.modelCounts()).thenReturn(List.of());
        assertEquals(404, service.make("toyota").status());
        assertEquals(404, service.make("../etc").status());
        assertEquals(404, service.model("toyota", "Hilux").status());
        assertEquals(404, service.province("narnia").status());
        verify(port, never()).publishedList(eq("../ETC"), isNull(), isNull(), anyInt());
    }

    @Test
    void theProvincePageUsesTheProvinceCode() {
        when(port.publishedList(null, null, "SAN_JOSE", SeoPageService.LIST_SIZE))
                .thenReturn(List.of(hilux(UUID.randomUUID(), "")));
        when(port.provinceCounts()).thenReturn(List.of(new SeoProvinceCount("SAN_JOSE", 7)));

        SeoPageService.Page page = service.province("san-jose");

        assertEquals(200, page.status());
        assertTrue(page.html().contains("<h1>Carros usados en venta en San José</h1>"));
        assertTrue(page.html().contains("7 carros publicados en San José"));
    }

    @Test
    void theSitemapListsLandingPagesAndListings() {
        UUID id = UUID.randomUUID();
        when(port.modelCounts()).thenReturn(List.of(new SeoModelCount("TOYOTA", "TOYOTA.HILUX", "Toyota", "Hilux", 3)));
        when(port.provinceCounts()).thenReturn(List.of(new SeoProvinceCount("HEREDIA", 3)));
        when(port.sitemapEntries(SeoPageService.SITEMAP_LISTINGS))
                .thenReturn(List.of(new SeoSitemapEntry(id, Instant.parse("2026-12-01T10:00:00Z"))));

        String xml = service.sitemap();

        assertTrue(xml.startsWith("<?xml"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/carros</loc>"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/carros/toyota</loc>"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/carros/toyota/hilux</loc>"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/carros/provincia/heredia</loc>"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/listings/" + id + "</loc><lastmod>2026-12-01</lastmod>"));
    }

    @Test
    void robotsKeepsPrivateAreasOutAndPointsToTheSitemap() {
        String robots = service.robots();

        assertTrue(robots.contains("Disallow: /api/"));
        assertTrue(robots.contains("Disallow: /my-listings"));
        assertTrue(robots.contains("Disallow: /credit/"));
        assertTrue(robots.contains("Sitemap: https://motoriacr.com/sitemap.xml"));
    }

    @Test
    void longDescriptionsAreCutAtAWord() {
        String text = SeoPageService.truncate("palabra ".repeat(40));
        assertTrue(text.length() <= SeoPageService.DESCRIPTION_MAX + 1);
        assertTrue(text.endsWith("…"));
    }

    /** add-informe-vehiculo: three figures of the model page, each with the number of listings it used. */
    @Test
    void theModelPageFiguresUseOnlyItsOwnListingsAndSayHowMany() {
        SeoListing first = hilux(UUID.randomUUID(), "a");
        SeoListing second = new SeoListing(UUID.randomUUID(), "Toyota Hilux 2020", "b", "Toyota", "Hilux", "TOYOTA",
                "TOYOTA.HILUX", 2020, 45000, new BigDecimal("21500000.00"), "CRC", "HEREDIA", "MANUAL", "DIESEL",
                null, Instant.parse("2026-12-01T10:00:00Z"), List.of());
        SeoListing dollars = new SeoListing(UUID.randomUUID(), "Toyota Hilux 2021", "c", "Toyota", "Hilux", "TOYOTA",
                "TOYOTA.HILUX", 2021, 20000, new BigDecimal("42000.00"), "USD", "HEREDIA", "MANUAL", "DIESEL", null,
                Instant.parse("2026-12-01T10:00:00Z"), List.of());

        String html = SeoPageService.marketFigures(List.of(first, second, dollars));

        assertTrue(html.contains("Precio promedio: <strong>₡20 000 000</strong>"), html);
        assertTrue(html.contains("₡18 500 000 a ₡21 500 000</strong> (2 anuncios en colones)"), html);
        assertTrue(html.contains("Kilometraje promedio: <strong>50 000 km</strong> (3 anuncios)"), html);
        assertTrue(html.contains("no un avalúo"), html);
        // One listing is not an average.
        assertEquals("", SeoPageService.marketFigures(List.of(first)));
        assertEquals("", SeoPageService.marketFigures(List.of()));
    }

    // ---------- add-bluebook: «Guía de precios» ----------

    @Test
    void theGuidePageOfAYearGivesItsFiguresAndTheDisclaimer() {
        when(bluebook.figures("HYUNDAI", "HYUNDAI.TUCSON", 2019)).thenReturn(java.util.Optional.of(
                new ai.motoria.common.port.BluebookSeoPort.GuideFigures("Hyundai", "Tucson", 2019, 9,
                        new java.math.BigDecimal("11300000"), new java.math.BigDecimal("11400000"),
                        new java.math.BigDecimal("10500000"), new java.math.BigDecimal("12000000"), 110000)));

        SeoPageService.Page page = service.guide("hyundai", "tucson", "2019");

        assertEquals(200, page.status());
        String html = page.html();
        assertTrue(html.contains("<title>Precio del Hyundai Tucson 2019 usado en Costa Rica | Guía de precios Motoria</title>"));
        assertTrue(html.contains("<link rel=\"canonical\" href=\"https://motoriacr.com/guia-de-precios/hyundai/tucson/2019\">"));
        assertTrue(html.contains("<h1>¿Cuánto vale un Hyundai Tucson 2019 usado en Costa Rica?</h1>"));
        assertTrue(html.contains("₡11 300 000"));
        assertTrue(html.contains("₡10 500 000 a ₡12 000 000"));
        assertTrue(html.contains("110 000 km"));
        assertTrue(html.contains("Referencia basada en anuncios publicados en Motoria. No es un avalúo."));
        assertTrue(html.contains("\"@type\":\"BreadcrumbList\""));
        assertTrue(html.contains("https://motoriacr.com/guia-de-precios/hyundai/tucson\""));
        assertTrue(html.contains("https://motoriacr.com/carros/hyundai/tucson"));
    }

    @Test
    void aGuidePageWithoutEnoughSampleDoesNotExist() {
        when(bluebook.figures("HYUNDAI", "HYUNDAI.TUCSON", 2012)).thenReturn(java.util.Optional.empty());

        assertEquals(404, service.guide("hyundai", "tucson", "2012").status());
        assertTrue(service.guide("hyundai", "tucson", "2012").html().contains("noindex"));
        assertEquals(404, service.guide("hyundai", "tucson", "20199").status());
        assertEquals(404, service.guide("Hyundai", "tucson", null).status());
        assertEquals(404, service.guide("hyundai", "../etc", "2019").status());
    }

    @Test
    void theSitemapListsTheGuideOnlyForGroupsWithEnoughSample() {
        java.time.LocalDate day = java.time.LocalDate.of(2026, 12, 21);
        when(bluebook.indexable()).thenReturn(List.of(
                new ai.motoria.common.port.BluebookSeoPort.GuideEntry("HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson",
                        0, day),
                new ai.motoria.common.port.BluebookSeoPort.GuideEntry("HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson",
                        2019, day)));

        String xml = service.sitemap();

        assertTrue(xml.contains("<loc>https://motoriacr.com/guia-de-precios</loc>"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/guia-de-precios/hyundai/tucson</loc><lastmod>2026-12-21</lastmod>"));
        assertTrue(xml.contains("<loc>https://motoriacr.com/guia-de-precios/hyundai/tucson/2019</loc>"));
        assertFalse(xml.contains("/guia-de-precios/hyundai/tucson/2018"));

        SeoPageService.Page hub = service.guideHub();
        assertEquals(200, hub.status());
        assertTrue(hub.html().contains("<h1>¿Cuánto vale su carro?</h1>"));
        assertTrue(hub.html().contains("href=\"https://motoriacr.com/guia-de-precios/hyundai/tucson\">Precio del Hyundai Tucson usado"));
    }
}
