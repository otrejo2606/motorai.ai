package ai.motoria.promotion.rest;

import ai.motoria.promotion.dto.VideoRequests;
import ai.motoria.promotion.dto.VideoViews;
import ai.motoria.promotion.service.SocialVideoService;
import ai.motoria.promotion.service.VideoWorkerAuth;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.UUID;

/**
 * Endpoints of the video render worker (add-videos-redes). Not for people: the worker authenticates with the shared
 * secret of {@link VideoWorkerAuth}. It can only read what the video it has taken needs and write its results.
 */
@Path("/internal/social-videos")
@PermitAll
public class SocialVideoWorkerResource {

    @Inject
    SocialVideoService service;

    @Inject
    VideoWorkerAuth auth;

    @POST
    @Path("/claim")
    @Produces(MediaType.APPLICATION_JSON)
    public Response claim(@HeaderParam(VideoWorkerAuth.HEADER) String token) {
        auth.check(token);
        return service.claim().map(job -> Response.ok(job).build()).orElseGet(() -> Response.noContent().build());
    }

    @GET
    @Path("/{id}/scenes/{index}/recording")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public byte[] recording(@HeaderParam(VideoWorkerAuth.HEADER) String token, @PathParam("id") UUID id,
                            @PathParam("index") int index) {
        auth.check(token);
        return service.workerRecording(id, index);
    }

    @GET
    @Path("/{id}/overdub")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public byte[] overdub(@HeaderParam(VideoWorkerAuth.HEADER) String token, @PathParam("id") UUID id) {
        auth.check(token);
        return service.workerOverdub(id);
    }

    @GET
    @Path("/{id}/scenes/{index}/photo")
    @Produces("image/jpeg")
    public byte[] photo(@HeaderParam(VideoWorkerAuth.HEADER) String token, @PathParam("id") UUID id,
                        @PathParam("index") int index) {
        auth.check(token);
        return service.workerPhoto(id, index);
    }

    @PUT
    @Path("/{id}/{part:video|cover}")
    @Consumes({"video/mp4", "image/jpeg", MediaType.APPLICATION_OCTET_STREAM})
    public Response upload(@HeaderParam(VideoWorkerAuth.HEADER) String token, @PathParam("id") UUID id,
                           @PathParam("part") String part, byte[] content) {
        auth.check(token);
        service.workerUpload(id, part, content);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/rendered")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response rendered(@HeaderParam(VideoWorkerAuth.HEADER) String token, @PathParam("id") UUID id,
                             @Valid VideoRequests.Rendered request) {
        auth.check(token);
        service.workerRendered(id, request);
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/failed")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response failed(@HeaderParam(VideoWorkerAuth.HEADER) String token, @PathParam("id") UUID id,
                           @Valid VideoRequests.Failed request) {
        auth.check(token);
        service.workerFailed(id, request);
        return Response.noContent().build();
    }
}
