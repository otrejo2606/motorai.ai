package ai.motoria.exchangerate.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.exchangerate.domain.LoadTrigger;
import ai.motoria.exchangerate.dto.ExchangeRateRequests;
import ai.motoria.exchangerate.dto.ExchangeRateViews;
import ai.motoria.exchangerate.service.ExchangeRateLoader;
import ai.motoria.exchangerate.service.ExchangeRateService;
import ai.motoria.exchangerate.service.ExchangeRateSettings;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.time.Instant;

/**
 * Backoffice of the daily exchange rate (add-tipo-cambio-bccr): history, status of the last load, «Cargar ahora» and
 * a manual rate when the BCCR is not reachable. The writes are audited.
 */
@Path("/backoffice/exchange-rates")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeExchangeRateResource {

    @Inject
    ExchangeRateService service;

    @Inject
    ExchangeRateLoader loader;

    @Inject
    ExchangeRateSettings settings;

    @GET
    public ExchangeRateViews.AdminStatus status() {
        return service.adminStatus();
    }

    @Audited
    @POST
    @Path("/load")
    public ExchangeRateViews.AdminStatus loadNow() {
        loader.load(LoadTrigger.MANUAL, settings.today(), Instant.now());
        return service.adminStatus();
    }

    @Audited
    @POST
    @Path("/manual")
    @Consumes(MediaType.APPLICATION_JSON)
    public ExchangeRateViews.DayRow manual(@Valid @NotNull ExchangeRateRequests.ManualRate request) {
        return service.registerManual(request);
    }
}
