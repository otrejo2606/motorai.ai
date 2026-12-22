package ai.motoria.bluebook.rest;

import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.bluebook.service.BluebookCoverageService;
import ai.motoria.common.audit.Audited;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * Backoffice of the price guide (add-bluebook): coverage of the last snapshot and a manual run of today's snapshot.
 */
@Path("/backoffice/bluebook")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeBluebookResource {

    @Inject
    BluebookCoverageService coverageService;

    @GET
    @Path("/coverage")
    public BluebookViews.Coverage coverage(@QueryParam("q") String text, @QueryParam("sample") String sample) {
        return coverageService.coverage(text, sample);
    }

    @POST
    @Path("/snapshots")
    @RolesAllowed("ADMIN")
    @Audited
    public BluebookViews.SnapshotOutcome snapshotNow() {
        return coverageService.snapshotNow();
    }
}
