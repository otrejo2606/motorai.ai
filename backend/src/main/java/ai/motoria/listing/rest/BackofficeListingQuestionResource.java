package ai.motoria.listing.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.ListingQuestionViews;
import ai.motoria.listing.service.ListingQuestionService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

/** Backoffice review of the public questions held by the moderation or reported by users. */
@Path("/backoffice/listing-questions")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeListingQuestionResource {

    @Inject
    ListingQuestionService service;

    @GET
    public PageResponse<ListingQuestionViews.ReviewItem> toReview(@QueryParam("page") @DefaultValue("0") int page,
                                                                  @QueryParam("size") @DefaultValue("20") int size) {
        return service.toReview(page, size);
    }

    @Audited
    @POST
    @Path("/{questionId}/approve")
    public void approve(@PathParam("questionId") UUID questionId) {
        service.approve(questionId);
    }

    @Audited
    @POST
    @Path("/{questionId}/remove")
    public void remove(@PathParam("questionId") UUID questionId,
                       @QueryParam("answerOnly") @DefaultValue("false") boolean answerOnly) {
        service.remove(questionId, answerOnly);
    }
}
