package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferStatus;
import ai.motoria.notary.dto.AssignNotaryRequest;
import ai.motoria.notary.dto.AssignableNotaryResponse;
import ai.motoria.notary.dto.CancelTransferRequest;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.service.TransferBackofficeService;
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

import java.util.List;
import java.util.UUID;

/**
 * Transfer tray of the backoffice (design D7): BACKOFFICE and ADMIN, as the appointment tray.
 */
@Path("/backoffice/transfers")
@RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BackofficeTransferResource {

    @Inject
    TransferBackofficeService backofficeService;

    /**
     * @param status empty lists the open ones
     * @param origin empty lists every origin; LISTING or EXTERNAL filters (add-tramite-notarial-externo)
     */
    @GET
    public PageResponse<TransferResponse> list(@QueryParam("status") TransferStatus status,
                                               @QueryParam("origin") TransferOrigin origin,
                                               @QueryParam("page") @DefaultValue("0") int page,
                                               @QueryParam("size") @DefaultValue("20") int size) {
        return backofficeService.list(status, origin, page, size);
    }

    @GET
    @Path("/{transferId}/assignable-notaries")
    public List<AssignableNotaryResponse> assignableNotaries(@PathParam("transferId") UUID transferId) {
        return backofficeService.assignableNotaries(transferId);
    }

    @Audited
    @POST
    @Path("/{transferId}/assign")
    public TransferResponse assign(@PathParam("transferId") UUID transferId,
                                   @Valid @NotNull AssignNotaryRequest request) {
        return backofficeService.assign(transferId, request.notaryApplicationId());
    }

    @Audited
    @POST
    @Path("/{transferId}/cancel")
    public TransferResponse cancel(@PathParam("transferId") UUID transferId,
                                   @Valid @NotNull CancelTransferRequest request) {
        return backofficeService.cancel(transferId, request.reason());
    }
}
