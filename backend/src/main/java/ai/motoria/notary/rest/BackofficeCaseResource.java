package ai.motoria.notary.rest;

import ai.motoria.common.security.Roles;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.service.BackofficeCaseService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/** Notarial files and their log in the backoffice (add-modulo-notarios D11). */
@Path("/backoffice/notary-cases")
@RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BackofficeCaseResource {

    @Inject
    BackofficeCaseService service;

    @GET
    @Path("/{id}")
    public CaseDetail get(@PathParam("id") UUID id) {
        return service.get(id);
    }

    @GET
    @Path("/{id}/events")
    public List<EventView> events(@PathParam("id") UUID id) {
        return service.events(id);
    }
}
