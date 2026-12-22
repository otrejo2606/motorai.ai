package ai.motoria.listing.rest;

import ai.motoria.common.security.DailyQuota;
import ai.motoria.listing.dto.ListingQuestionViews;
import ai.motoria.listing.service.ListingQuestionService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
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

/** Public questions of a listing: anyone reads, anyone signed in asks and reports, the seller answers and hides. */
@Path("/listings/{listingId}/questions")
@Produces(MediaType.APPLICATION_JSON)
public class ListingQuestionResource {

    @Inject
    ListingQuestionService service;

    @GET
    @PermitAll
    public ListingQuestionViews.Page list(@PathParam("listingId") UUID listingId,
                                         @QueryParam("page") @DefaultValue("0") int page,
                                         @QueryParam("size") @DefaultValue("20") int size) {
        return service.list(listingId, page, size);
    }

    @DailyQuota(value = "listing-questions", defaultLimit = 20)
    @POST
    @Authenticated
    @Consumes(MediaType.APPLICATION_JSON)
    public ListingQuestionViews.Question ask(@PathParam("listingId") UUID listingId,
                                             @Valid @NotNull ListingQuestionViews.AskRequest request) {
        return service.ask(listingId, request.text());
    }

    @POST
    @Path("/{questionId}/answer")
    @Authenticated
    @Consumes(MediaType.APPLICATION_JSON)
    public ListingQuestionViews.Question answer(@PathParam("listingId") UUID listingId,
                                                @PathParam("questionId") UUID questionId,
                                                @Valid @NotNull ListingQuestionViews.AnswerRequest request) {
        return service.answer(listingId, questionId, request.text());
    }

    @POST
    @Path("/{questionId}/hide")
    @Authenticated
    public ListingQuestionViews.Question hide(@PathParam("listingId") UUID listingId,
                                              @PathParam("questionId") UUID questionId) {
        return service.hide(listingId, questionId, true);
    }

    @POST
    @Path("/{questionId}/show")
    @Authenticated
    public ListingQuestionViews.Question show(@PathParam("listingId") UUID listingId,
                                              @PathParam("questionId") UUID questionId) {
        return service.hide(listingId, questionId, false);
    }

    @POST
    @Path("/{questionId}/report")
    @Authenticated
    @Consumes(MediaType.APPLICATION_JSON)
    public void report(@PathParam("listingId") UUID listingId, @PathParam("questionId") UUID questionId,
                       @Valid ListingQuestionViews.ReportRequest request) {
        service.report(listingId, questionId, request == null ? null : request.reason());
    }

    @POST
    @Path("/{questionId}/report")
    @Authenticated
    @Consumes(MediaType.WILDCARD)
    public void reportWithoutBody(@PathParam("listingId") UUID listingId, @PathParam("questionId") UUID questionId) {
        service.report(listingId, questionId, null);
    }
}
