package ai.motoria.financing.rest;

import ai.motoria.financing.dto.ComparisonViews.ComparisonRequest;
import ai.motoria.financing.dto.ComparisonViews.ComparisonView;
import ai.motoria.financing.service.CreditComparisonService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * The credit comparison (add-comparador-credito): public; with a session and a financial profile each offer also carries
 * the debt capacity. Comparing never consults the credit bureau.
 */
@Path("/financing/comparisons")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class CreditComparisonResource {

    @Inject
    CreditComparisonService comparisonService;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public ComparisonView compare(@Valid @NotNull ComparisonRequest request) {
        return comparisonService.compare(request);
    }
}
