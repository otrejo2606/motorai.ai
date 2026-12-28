package ai.motoria.promotion.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
import ai.motoria.promotion.domain.SocialNetwork;
import ai.motoria.promotion.domain.SocialPostStatus;
import ai.motoria.promotion.dto.PromotionRequests;
import ai.motoria.promotion.dto.PromotionViews;
import ai.motoria.promotion.service.SocialPostService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Review tray of the social posts (add-promocion-redes, design D3): nothing is published without a person of the
 * backoffice approving it.
 */
@Path("/backoffice/social-posts")
@RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
public class SocialPostBackofficeResource {

    @Inject
    SocialPostService socialPostService;

    @GET
    public PageResponse<PromotionViews.SocialPost> list(@QueryParam("status") SocialPostStatus status,
                                                        @QueryParam("network") SocialNetwork network,
                                                        @QueryParam("page") @DefaultValue("0") int page,
                                                        @QueryParam("size") @DefaultValue("20") int size) {
        return socialPostService.list(status, network, page, size);
    }

    @GET
    @Path("/{postId}")
    public PromotionViews.SocialPost get(@PathParam("postId") UUID postId) {
        return socialPostService.get(postId);
    }

    @Audited
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(@Valid @NotNull PromotionRequests.CreateSocialPost request) {
        return Response.status(Response.Status.CREATED)
                .entity(socialPostService.create(request.listingId(), request.network())).build();
    }

    @Audited
    @PUT
    @Path("/{postId}/caption")
    @Consumes(MediaType.APPLICATION_JSON)
    public PromotionViews.SocialPost editCaption(@PathParam("postId") UUID postId,
                                                 @Valid @NotNull PromotionRequests.EditCaption request) {
        return socialPostService.editCaption(postId, request.caption());
    }

    /** add-captacion-mercado D9: a roundup of up to five published listings of a theme. */
    @Audited
    @POST
    @Path("/roundups")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response createRoundup(@Valid @NotNull PromotionRequests.CreateRoundup request) {
        return Response.status(Response.Status.CREATED)
                .entity(socialPostService.createRoundup(request.theme(), request.network())).build();
    }

    @Audited
    @POST
    @Path("/{postId}/render")
    public PromotionViews.SocialPost render(@PathParam("postId") UUID postId) {
        return socialPostService.render(postId);
    }

    @Audited
    @POST
    @Path("/{postId}/approve")
    public PromotionViews.SocialPost approve(@PathParam("postId") UUID postId) {
        return socialPostService.approve(postId);
    }

    @Audited
    @POST
    @Path("/{postId}/reject")
    @Consumes(MediaType.APPLICATION_JSON)
    public PromotionViews.SocialPost reject(@PathParam("postId") UUID postId,
                                            @Valid @NotNull PromotionRequests.Reject request) {
        return socialPostService.reject(postId, request.reason());
    }

    @Audited
    @POST
    @Path("/{postId}/publish")
    public PromotionViews.SocialPost publish(@PathParam("postId") UUID postId) {
        return socialPostService.publish(postId);
    }

    @Audited
    @POST
    @Path("/{postId}/mark-published")
    @Consumes(MediaType.APPLICATION_JSON)
    public PromotionViews.SocialPost markPublished(@PathParam("postId") UUID postId,
                                                   @Valid @NotNull PromotionRequests.MarkPublished request) {
        return socialPostService.markPublished(postId, request.externalUrl());
    }
}
