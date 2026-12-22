package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.notary.dto.CancelTransferRequest;
import ai.motoria.notary.dto.CreateTransferRequest;
import ai.motoria.notary.dto.TransferConsentRequest;
import ai.motoria.notary.dto.TransferConsentVersionResponse;
import ai.motoria.notary.dto.TransferResponse;
import ai.motoria.notary.service.TransferService;
import io.quarkus.security.Authenticated;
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
 * «Mis traspasos» of the buyer and the seller (add-citas-y-compraventa, design D7). Any authenticated party of a
 * completed visit; someone who is not a party gets 404.
 */
@Path("/transfers")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class TransferResource {

    @Inject
    TransferService transferService;

    @Audited
    @POST
    public TransferResponse request(@Valid @NotNull CreateTransferRequest request) {
        return transferService.request(request);
    }

    @GET
    @Path("/consent-version")
    public TransferConsentVersionResponse consentVersion() {
        return new TransferConsentVersionResponse(transferService.consentVersion());
    }

    @GET
    @Path("/mine")
    public PageResponse<TransferResponse> mine(@QueryParam("page") @DefaultValue("0") int page,
                                               @QueryParam("size") @DefaultValue("20") int size) {
        return transferService.mine(page, size);
    }

    @GET
    @Path("/{transferId}")
    public TransferResponse get(@PathParam("transferId") UUID transferId) {
        return transferService.get(transferId);
    }

    @Audited
    @POST
    @Path("/{transferId}/consent")
    public TransferResponse consent(@PathParam("transferId") UUID transferId,
                                    @Valid @NotNull TransferConsentRequest request) {
        return transferService.consent(transferId, request.granted(), request.consentVersion());
    }

    @Audited
    @POST
    @Path("/{transferId}/cancel")
    public TransferResponse cancel(@PathParam("transferId") UUID transferId,
                                   @Valid CancelTransferRequest request) {
        return transferService.cancel(transferId, request == null ? null : request.reason());
    }
}
