package ai.motoria.subscription.rest;

import ai.motoria.subscription.dto.AgencyPlanViews;
import ai.motoria.subscription.service.AgencyPlanCatalog;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** Public page «Agencias» (add-plan-maestro-comercial D5): plans from configuration, never hard-coded in the portal. */
@Path("/agency-plans")
@Produces(MediaType.APPLICATION_JSON)
public class AgencyPlanResource {

    @Inject
    AgencyPlanCatalog catalog;

    @GET
    @PermitAll
    public AgencyPlanViews.Catalog plans() {
        return new AgencyPlanViews.Catalog(catalog.plans().stream().map(AgencyPlanViews.Plan::of).toList(),
                catalog.currency(), catalog.active(), catalog.quoteAbove(), catalog.contactEmail().orElse(null));
    }
}
