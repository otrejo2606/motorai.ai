package ai.motoria.appointment.rest;

import ai.motoria.appointment.dto.SafePointResponse;
import ai.motoria.appointment.service.SafePointService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

/**
 * Active safe points the buyer can choose (add-citas-y-compraventa, design D2). The list is public
 * (add-disponibilidad-publica-precio-tarjeta): the listing page shows the visit block to anyone, signed in or not;
 * a safe point carries only its name, place and opening hours, never data of a person. Any other method added here
 * stays authenticated by the class annotation.
 */
@Path("/safe-points")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class SafePointResource {

    @Inject
    SafePointService safePointService;

    @GET
    @PermitAll
    public List<SafePointResponse> listActive() {
        return safePointService.listActive();
    }
}
