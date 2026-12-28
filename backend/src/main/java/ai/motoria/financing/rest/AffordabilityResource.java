package ai.motoria.financing.rest;

import ai.motoria.financing.dto.AffordabilityViews.AffordabilityRequest;
import ai.motoria.financing.dto.AffordabilityViews.AffordabilityView;
import ai.motoria.financing.service.AffordabilityService;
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
 * «¿Qué carro me alcanza?» (add-que-carro-me-alcanza): public, like the comparison; with a session and a financial
 * profile the installment can come from the debt capacity. Never consults the credit bureau. Limited per client and
 * endpoint by RateLimitingFilter, as every public endpoint.
 */
@Path("/financing/affordability")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class AffordabilityResource {

    @Inject
    AffordabilityService affordabilityService;

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public AffordabilityView affordability(@Valid @NotNull AffordabilityRequest request) {
        return affordabilityService.affordability(request);
    }
}
