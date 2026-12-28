package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
import ai.motoria.notary.dto.AdvanceTransferRequest;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.service.NotaryTransferService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/**
 * Transfers assigned to the notary in the portal (design D7): role NOTARY and, per transfer, being its notary.
 */
@Path("/notary/transfers")
@RolesAllowed(Roles.NOTARY)
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class NotaryTransferResource {

    @Inject
    NotaryTransferService notaryTransferService;

    @GET
    public PageResponse<TransferResponse> assigned(@QueryParam("page") @DefaultValue("0") int page,
                                                   @QueryParam("size") @DefaultValue("20") int size) {
        return notaryTransferService.assigned(page, size);
    }

    @GET
    @Path("/{transferId}")
    public TransferResponse get(@PathParam("transferId") UUID transferId) {
        return notaryTransferService.get(transferId);
    }

    @Audited
    @POST
    @Path("/{transferId}/status")
    public TransferResponse advance(@PathParam("transferId") UUID transferId,
                                    @Valid @NotNull AdvanceTransferRequest request) {
        return notaryTransferService.advance(transferId, request.status(), request.scheduledAt(), request.note());
    }
}
