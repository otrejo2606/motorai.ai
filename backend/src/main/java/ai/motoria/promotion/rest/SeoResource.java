package ai.motoria.promotion.rest;

import ai.motoria.promotion.service.SeoPageService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Pages for search engines (add-seo-portal). The web server sends search robots here for listings and the
 * {@code /carros} landing pages, and everyone here for {@code /sitemap.xml} and {@code /robots.txt}; people get the
 * single page application.
 */
@Path("/seo")
@PermitAll
public class SeoResource {

    private static final String HTML = MediaType.TEXT_HTML + ";charset=UTF-8";
    private static final String CSP = "default-src 'none'; img-src https: http:; style-src 'unsafe-inline'";

    @Inject
    SeoPageService seoPageService;

    @GET
    @Path("/listings/{listingId}")
    @Produces(HTML)
    public Response listing(@PathParam("listingId") UUID listingId) {
        return html(seoPageService.listing(listingId));
    }

    @GET
    @Path("/carros")
    @Produces(HTML)
    public Response hub() {
        return html(seoPageService.hub());
    }

    @GET
    @Path("/motos")
    @Produces(HTML)
    public Response motos() {
        return html(seoPageService.section("motos"));
    }

    @GET
    @Path("/cuadraciclos")
    @Produces(HTML)
    public Response cuadraciclos() {
        return html(seoPageService.section("cuadraciclos"));
    }

    @GET
    @Path("/casas-rodantes")
    @Produces(HTML)
    public Response casasRodantes() {
        return html(seoPageService.section("casas-rodantes"));
    }

    @GET
    @Path("/carros/provincia/{province}")
    @Produces(HTML)
    public Response province(@PathParam("province") String province) {
        return html(seoPageService.province(province));
    }

    @GET
    @Path("/carros/{make}")
    @Produces(HTML)
    public Response make(@PathParam("make") String make) {
        return html(seoPageService.make(make));
    }

    @GET
    @Path("/carros/{make}/{model}")
    @Produces(HTML)
    public Response model(@PathParam("make") String make, @PathParam("model") String model) {
        return html(seoPageService.model(make, model));
    }

    // add-bluebook: «Guía de precios».
    @GET
    @Path("/guia-de-precios")
    @Produces(HTML)
    public Response guideHub() {
        return html(seoPageService.guideHub());
    }

    @GET
    @Path("/guia-de-precios/{make}/{model}")
    @Produces(HTML)
    public Response guideModel(@PathParam("make") String make, @PathParam("model") String model) {
        return html(seoPageService.guide(make, model, null));
    }

    @GET
    @Path("/guia-de-precios/{make}/{model}/{year}")
    @Produces(HTML)
    public Response guideYear(@PathParam("make") String make, @PathParam("model") String model,
                              @PathParam("year") String year) {
        return html(seoPageService.guide(make, model, year));
    }

    @GET
    @Path("/sitemap.xml")
    @Produces(MediaType.APPLICATION_XML + ";charset=UTF-8")
    public Response sitemap() {
        return Response.ok(seoPageService.sitemap())
                .header("Cache-Control", "public, max-age=3600")
                .header("X-Content-Type-Options", "nosniff")
                .build();
    }

    @GET
    @Path("/robots.txt")
    @Produces(MediaType.TEXT_PLAIN + ";charset=UTF-8")
    public Response robots() {
        return Response.ok(seoPageService.robots())
                .header("Cache-Control", "public, max-age=3600")
                .header("X-Content-Type-Options", "nosniff")
                .build();
    }

    private static Response html(SeoPageService.Page page) {
        return Response.status(page.status()).entity(page.html())
                .header("Cache-Control", page.status() == 200 ? "public, max-age=600" : "public, max-age=60")
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", CSP)
                .build();
    }
}
