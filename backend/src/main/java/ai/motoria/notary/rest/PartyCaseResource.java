package ai.motoria.notary.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.notary.dto.NotaryCaseDtos.AcceptRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.CaseDetail;
import ai.motoria.notary.dto.NotaryCaseDtos.ChangeRequestRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.CheckoutView;
import ai.motoria.notary.dto.NotaryCaseDtos.CodeRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.DiffView;
import ai.motoria.notary.dto.NotaryCaseDtos.DocumentRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.EventView;
import ai.motoria.notary.dto.NotaryCaseDtos.UrlView;
import ai.motoria.notary.service.PartyCaseService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/**
 * The notarial file for the buyer and the seller (add-modulo-notarios). Anyone who is not a party gets 404.
 */
@Path("/transfers/{transferId}/case")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PartyCaseResource {

    @Inject
    PartyCaseService service;

    @GET
    public CaseDetail get(@PathParam("transferId") UUID transferId) {
        return service.get(transferId);
    }

    @GET
    @Path("/draft/pdf")
    public UrlView pdf(@PathParam("transferId") UUID transferId) {
        return service.draftPdf(transferId);
    }

    @GET
    @Path("/draft/diff")
    public DiffView diff(@PathParam("transferId") UUID transferId) {
        return service.diff(transferId);
    }

    @Audited
    @POST
    @Path("/change-requests")
    public CaseDetail changeRequest(@PathParam("transferId") UUID transferId,
                                    @Valid @NotNull ChangeRequestRequest request) {
        return service.requestChange(transferId, request.comment());
    }

    @Audited
    @POST
    @Path("/code")
    public CaseDetail code(@PathParam("transferId") UUID transferId, @Valid @NotNull CodeRequest request) {
        return service.requestCode(transferId, request.channel(), request.version(), request.pdfSha256());
    }

    @Audited
    @POST
    @Path("/accept")
    public CaseDetail accept(@PathParam("transferId") UUID transferId, @Valid @NotNull AcceptRequest request) {
        return service.accept(transferId, request.code(), request.version(), request.pdfSha256());
    }

    @Audited
    @POST
    @Path("/documents")
    public CaseDetail upload(@PathParam("transferId") UUID transferId, @Valid @NotNull DocumentRequest request) {
        return service.uploadDocument(transferId, request.type(), request.mediaId());
    }

    @GET
    @Path("/documents/{documentId}/url")
    public UrlView documentUrl(@PathParam("transferId") UUID transferId,
                               @PathParam("documentId") UUID documentId) {
        return service.documentUrl(transferId, documentId);
    }

    @Audited
    @POST
    @Path("/fees/checkout")
    public CheckoutView checkout(@PathParam("transferId") UUID transferId) {
        return service.checkout(transferId);
    }

    @GET
    @Path("/events")
    public List<EventView> events(@PathParam("transferId") UUID transferId) {
        return service.events(transferId);
    }
}
