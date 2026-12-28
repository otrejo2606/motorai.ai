package ai.motoria.financing.rest;

import ai.motoria.financing.dto.FinancingViews.ProductView;
import ai.motoria.financing.dto.FinancingViews.ScheduleView;
import ai.motoria.financing.dto.FinancingViews.SimulationRequest;
import ai.motoria.financing.dto.FinancingViews.SimulationView;
import ai.motoria.financing.service.BankCatalogService;
import ai.motoria.financing.service.CreditStudyService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Public side of the credit study (add-estudio-crediticio D4): the products banks offer, the simulation on a car and
 * the amortization table. A signed-in buyer with a financial profile also gets their debt capacity.
 */
@Path("/financing")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class FinancingResource {

    @Inject
    BankCatalogService catalogService;

    @Inject
    CreditStudyService creditStudyService;

    @GET
    @Path("/products")
    public List<ProductView> products() {
        return catalogService.offeredProducts();
    }

    @POST
    @Path("/simulations")
    @Consumes(MediaType.APPLICATION_JSON)
    public SimulationView simulate(@Valid @NotNull SimulationRequest request) {
        return creditStudyService.simulate(request);
    }

    @GET
    @Path("/products/{productId}/schedule")
    public ScheduleView schedule(@PathParam("productId") UUID productId,
                                 @QueryParam("loanAmount") BigDecimal loanAmount,
                                 @QueryParam("termMonths") int termMonths) {
        return creditStudyService.schedule(productId, loanAmount, termMonths);
    }
}
