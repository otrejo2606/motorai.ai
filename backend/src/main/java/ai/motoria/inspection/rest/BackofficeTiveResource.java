package ai.motoria.inspection.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.inspection.domain.TiveCardStatus;
import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.service.TiveCardService;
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
 * add-lectura-tive-dekra: review of the TIVE cards. The analyst sees the original file next to the read data,
 * corrects and confirms; only a confirmed card counts.
 */
@Path("/backoffice/tive-cards")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeTiveResource {

    @Inject
    TiveCardService tiveCardService;

    @GET
    public PageResponse<TiveViews.QueueItem> queue(@QueryParam("status") TiveCardStatus status,
                                                   @QueryParam("page") @DefaultValue("0") int page,
                                                   @QueryParam("size") @DefaultValue("20") int size) {
        return tiveCardService.queue(status, page, size);
    }

    @GET
    @Path("/{cardId}")
    public TiveViews.Review review(@PathParam("cardId") UUID cardId) {
        return tiveCardService.review(cardId);
    }

    /** Short-lived link to the original photo or PDF. */
    @GET
    @Path("/{cardId}/file")
    public TiveViews.FileView file(@PathParam("cardId") UUID cardId) {
        return tiveCardService.file(cardId);
    }

    /** Checks of the data as the analyst is correcting it; nothing is saved. */
    @Audited
    @POST
    @Path("/{cardId}/check")
    public TiveViews.Preview check(@PathParam("cardId") UUID cardId, @Valid @NotNull TiveViews.DataRequest request) {
        return tiveCardService.check(cardId, request.data());
    }

    @Audited
    @POST
    @Path("/{cardId}/confirm")
    public TiveViews.Review confirm(@PathParam("cardId") UUID cardId, @Valid @NotNull TiveViews.ConfirmRequest request) {
        return tiveCardService.confirm(cardId, request);
    }

    @Audited
    @POST
    @Path("/{cardId}/reject")
    public TiveViews.Review reject(@PathParam("cardId") UUID cardId, @Valid @NotNull TiveViews.RejectRequest request) {
        return tiveCardService.reject(cardId, request.note());
    }
}
