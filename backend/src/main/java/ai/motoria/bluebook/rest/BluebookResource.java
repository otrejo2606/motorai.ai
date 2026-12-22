package ai.motoria.bluebook.rest;

import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.bluebook.service.BluebookService;
import ai.motoria.common.security.DailyQuota;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * «Guía de precios» (add-bluebook): public and aggregated. A reference built with the listings published in Motoria,
 * not an appraisal. No listing id, plate, seller nor fiscal value in any answer. Each endpoint has a daily quota per
 * reader on top of the per-minute limit, so the guide cannot be harvested.
 */
@Path("/bluebook")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class BluebookResource {

    @Inject
    BluebookService bluebookService;

    /**
     * {@code GET /bluebook?make=toyota&model=hilux[&year=2018]}: figures of a model, or of one of its years.
     */
    @GET
    @DailyQuota(value = "bluebook", defaultLimit = 600)
    public Response guide(@QueryParam("make") String make, @QueryParam("model") String model,
                          @QueryParam("year") Integer year) {
        return cached(bluebookService.guide(make, model, year));
    }

    /** Years of a model that have listings, and whether each reaches the minimum sample. */
    @GET
    @Path("/years")
    @DailyQuota(value = "bluebook", defaultLimit = 600)
    public Response years(@QueryParam("make") String make, @QueryParam("model") String model) {
        List<BluebookViews.YearCount> years = bluebookService.guide(make, model, null).years();
        return cached(years);
    }

    /** Models with enough sample in the last daily snapshot, biggest first. */
    @GET
    @Path("/models")
    @DailyQuota(value = "bluebook", defaultLimit = 600)
    public Response models(@QueryParam("limit") @DefaultValue("24") int limit) {
        return cached(bluebookService.models(limit));
    }

    private static Response cached(Object entity) {
        return Response.ok(entity).header("Cache-Control", "public, max-age=300").build();
    }
}
