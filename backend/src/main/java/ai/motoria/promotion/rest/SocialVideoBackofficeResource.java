package ai.motoria.promotion.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.security.Roles;
import ai.motoria.promotion.domain.SocialVideoStatus;
import ai.motoria.promotion.dto.VideoRequests;
import ai.motoria.promotion.dto.VideoViews;
import ai.motoria.promotion.service.SocialVideoService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Videos for the social networks in the backoffice (add-videos-redes): script per scene, voice recorded in the browser
 * scene by scene, and the rendered MP4 to preview and download.
 */
@Path("/backoffice/social-videos")
@RolesAllowed({Roles.BACKOFFICE, Roles.ADMIN})
@Produces(MediaType.APPLICATION_JSON)
public class SocialVideoBackofficeResource {

    @Inject
    SocialVideoService service;

    @GET
    public PageResponse<VideoViews.SocialVideo> list(@QueryParam("status") SocialVideoStatus status,
                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return service.list(status, page, size);
    }

    @Audited
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(@Valid @NotNull VideoRequests.Create request) {
        return Response.status(Response.Status.CREATED).entity(service.create(request)).build();
    }

    @GET
    @Path("/{id}")
    public VideoViews.SocialVideo get(@PathParam("id") UUID id) {
        return service.get(id);
    }

    @Audited
    @PUT
    @Path("/{id}/scenes/{index}")
    @Consumes(MediaType.APPLICATION_JSON)
    public VideoViews.SocialVideo editScene(@PathParam("id") UUID id, @PathParam("index") int index,
                                            @Valid @NotNull VideoRequests.EditScene request) {
        return service.editScene(id, index, request);
    }

    @Audited
    @PUT
    @Path("/{id}/voice")
    @Consumes(MediaType.APPLICATION_JSON)
    public VideoViews.SocialVideo changeVoice(@PathParam("id") UUID id, @Valid @NotNull VideoRequests.ChangeVoice request) {
        return service.changeVoice(id, request);
    }

    /** The body is the recording itself (audio/webm from the browser, or another audio type). */
    @Audited
    @PUT
    @Path("/{id}/scenes/{index}/recording")
    @Consumes({"audio/webm", "audio/ogg", "audio/mp4", "audio/mpeg", "audio/wav", "audio/x-wav", "audio/aac",
            MediaType.APPLICATION_OCTET_STREAM})
    public VideoViews.SocialVideo record(@PathParam("id") UUID id, @PathParam("index") int index,
                                         @HeaderParam(HttpHeaders.CONTENT_TYPE) String contentType, byte[] audio) {
        return service.record(id, index, contentType, audio);
    }

    @GET
    @Path("/{id}/scenes/{index}/recording-url")
    public VideoViews.MediaUrl recordingUrl(@PathParam("id") UUID id, @PathParam("index") int index) {
        return service.recordingUrl(id, index);
    }

    /** Voice recorded in one take while watching the finished video; the video is queued again with it. */
    @Audited
    @PUT
    @Path("/{id}/overdub")
    @Consumes({"audio/webm", "audio/ogg", "audio/mp4", "audio/mpeg", "audio/wav", "audio/x-wav", "audio/aac",
            MediaType.APPLICATION_OCTET_STREAM})
    public VideoViews.SocialVideo overdub(@PathParam("id") UUID id,
                                          @HeaderParam(HttpHeaders.CONTENT_TYPE) String contentType, byte[] audio) {
        return service.overdub(id, contentType, audio);
    }

    @Audited
    @DELETE
    @Path("/{id}/overdub")
    public VideoViews.SocialVideo removeOverdub(@PathParam("id") UUID id) {
        return service.removeOverdub(id);
    }

    @GET
    @Path("/{id}/overdub-url")
    public VideoViews.MediaUrl overdubUrl(@PathParam("id") UUID id) {
        return service.overdubUrl(id);
    }

    @Audited
    @POST
    @Path("/{id}/render")
    public VideoViews.SocialVideo render(@PathParam("id") UUID id) {
        return service.render(id);
    }

    @GET
    @Path("/{id}/video-url")
    public VideoViews.MediaUrl videoUrl(@PathParam("id") UUID id) {
        return service.videoUrl(id);
    }

    @GET
    @Path("/{id}/cover-url")
    public VideoViews.MediaUrl coverUrl(@PathParam("id") UUID id) {
        return service.coverUrl(id);
    }
}
