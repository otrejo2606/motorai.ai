package ai.motoria.notary.rest;

import ai.motoria.common.security.Roles;
import ai.motoria.notary.domain.DeedText;
import ai.motoria.notary.dto.NotaryCaseDtos.TemplateRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.TemplateVariablesView;
import ai.motoria.notary.dto.NotaryCaseDtos.TemplateView;
import ai.motoria.notary.service.DeedTemplateService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/** Templates of deeds (add-modulo-notarios D8): the notary's own and the global ones of the backoffice. */
public final class DeedTemplateResources {

    private DeedTemplateResources() {
    }

    @Path("/notary/deed-templates")
    @RolesAllowed(Roles.NOTARY)
    @Produces(MediaType.APPLICATION_JSON)
    @Consumes(MediaType.APPLICATION_JSON)
    public static class Notary {

        @Inject
        DeedTemplateService service;

        @GET
        public List<TemplateView> list() {
            return service.forNotary();
        }

        @GET
        @Path("/variables")
        public TemplateVariablesView variables() {
            return new TemplateVariablesView(DeedText.VARIABLES);
        }

        @POST
        public TemplateView create(@Valid @NotNull TemplateRequest request) {
            return service.create(request, false);
        }

        @PUT
        @Path("/{id}")
        public TemplateView update(@PathParam("id") UUID id, @Valid @NotNull TemplateRequest request) {
            return service.update(id, request, false);
        }
    }

    @Path("/backoffice/deed-templates")
    @RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
    @Produces(MediaType.APPLICATION_JSON)
    @Consumes(MediaType.APPLICATION_JSON)
    public static class Backoffice {

        @Inject
        DeedTemplateService service;

        @GET
        public List<TemplateView> list() {
            return service.global();
        }

        @GET
        @Path("/variables")
        public TemplateVariablesView variables() {
            return new TemplateVariablesView(DeedText.VARIABLES);
        }

        @POST
        public TemplateView create(@Valid @NotNull TemplateRequest request) {
            return service.create(request, true);
        }

        @PUT
        @Path("/{id}")
        public TemplateView update(@PathParam("id") UUID id, @Valid @NotNull TemplateRequest request) {
            return service.update(id, request, true);
        }
    }
}
