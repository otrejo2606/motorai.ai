package ai.motoria.exchangerate.rest;

import ai.motoria.exchangerate.dto.ExchangeRateViews;
import ai.motoria.exchangerate.service.ExchangeRateService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * Public read of the daily exchange rate (add-tipo-cambio-bccr): the rate in force, its date and source, the
 * variations against 1, 7 and 30 days and the last 30 days for a chart. The same for everyone and cacheable.
 */
@Path("/exchange-rates")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class ExchangeRateResource {

    @Inject
    ExchangeRateService service;

    @GET
    @Path("/current")
    public Response current() {
        ExchangeRateViews.CurrentRate view = service.publicView();
        return Response.ok(view).header("Cache-Control", "public, max-age=600").build();
    }
}
