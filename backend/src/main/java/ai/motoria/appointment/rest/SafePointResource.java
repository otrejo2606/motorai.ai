package ai.motoria.appointment.rest;

import ai.motoria.appointment.dto.SafePointResponse;
import ai.motoria.appointment.service.SafePointService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

/**
 * Active safe points the buyer can choose (add-citas-y-compraventa, design D2).
 */
@Path("/safe-points")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class SafePointResource {

    @Inject
    SafePointService safePointService;

    @GET
    public List<SafePointResponse> listActive() {
        return safePointService.listActive();
    }
}
