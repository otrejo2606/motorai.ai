package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.notary.dto.NotaryCaseDtos.AcceptInviteRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteAccepted;
import ai.motoria.notary.dto.NotaryCaseDtos.InvitePreview;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteTokenRequest;
import ai.motoria.notary.service.ExternalCaseService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * The invitation of a party to an external notarial file (add-tramite-notarial-externo). Any authenticated account may
 * present a token; the token travels in the body (never in the address, so it does not reach the access logs) and an
 * unknown one answers 404.
 */
@Path("/transfer-invites")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TransferInviteResource {

    @Inject
    ExternalCaseService service;

    @POST
    @Path("/preview")
    public InvitePreview preview(@Valid @NotNull InviteTokenRequest request) {
        return service.preview(request.token());
    }

    @Audited
    @POST
    @Path("/accept")
    public InviteAccepted accept(@Valid @NotNull AcceptInviteRequest request) {
        return service.accept(request);
    }
}
