package ai.motoria.inspection.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.inspection.domain.InspectionStatus;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.service.InspectionReviewService;
import ai.motoria.inspection.service.ObdReportService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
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

import java.util.UUID;

/**
 * Analyst tray and decision on inspections (F2 design D9). BACKOFFICE and ADMIN.
 */
@Path("/backoffice/inspections")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({"BACKOFFICE", "ADMIN"})
public class BackofficeInspectionResource {

    @Inject
    ObdReportService obdReportService;

    /** add-lectura-obd: short-lived URL of the original scanner report (private evidence). */
    @GET
    @Path("/{inspectionId}/obd-report/file")
    public InspectionViews.ObdReportFile obdReportFile(@PathParam("inspectionId") UUID inspectionId) {
        return obdReportService.reportFile(inspectionId);
    }


    @Inject
    InspectionReviewService inspectionReviewService;

    @GET
    public PageResponse<InspectionViews.Summary> tray(@QueryParam("status") InspectionStatus status,
                                                      @QueryParam("page") @DefaultValue("0") int page,
                                                      @QueryParam("size") @DefaultValue("20") int size) {
        return inspectionReviewService.tray(status, page, size);
    }

    @GET
    @Path("/{inspectionId}")
    public InspectionViews.ReviewDetail detail(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionReviewService.detail(inspectionId);
    }

    @Audited
    @PUT
    @Path("/{inspectionId}/readings")
    public InspectionViews.ReviewDetail correctReadings(@PathParam("inspectionId") UUID inspectionId,
                                                        @Valid InspectionRequests.CorrectReadings request) {
        return inspectionReviewService.correctReadings(inspectionId, request);
    }

    @Audited
    @POST
    @Path("/{inspectionId}/findings")
    public InspectionViews.ReviewDetail addFinding(@PathParam("inspectionId") UUID inspectionId,
                                                   @Valid InspectionRequests.AddFinding request) {
        return inspectionReviewService.addFinding(inspectionId, request);
    }

    @Audited
    @PUT
    @Path("/{inspectionId}/findings/{findingId}")
    public InspectionViews.ReviewDetail reviewFinding(@PathParam("inspectionId") UUID inspectionId,
                                                      @PathParam("findingId") UUID findingId,
                                                      @Valid InspectionRequests.ReviewFinding request) {
        return inspectionReviewService.reviewFinding(inspectionId, findingId, request);
    }

    @Audited
    @PUT
    @Path("/{inspectionId}/alerts/{alertId}")
    public InspectionViews.ReviewDetail resolveAlert(@PathParam("inspectionId") UUID inspectionId,
                                                     @PathParam("alertId") UUID alertId,
                                                     @Valid InspectionRequests.ResolveAlert request) {
        return inspectionReviewService.resolveAlert(inspectionId, alertId, request);
    }

    @Audited
    @POST
    @Path("/{inspectionId}/approve")
    public InspectionViews.Inspection approve(@PathParam("inspectionId") UUID inspectionId,
                                              @Valid InspectionRequests.Approve request) {
        return inspectionReviewService.approve(inspectionId, request);
    }

    @Audited
    @POST
    @Path("/{inspectionId}/reject")
    public InspectionViews.Inspection reject(@PathParam("inspectionId") UUID inspectionId,
                                             @Valid InspectionRequests.Reject request) {
        return inspectionReviewService.reject(inspectionId, request);
    }

    @Audited
    @POST
    @Path("/{inspectionId}/reanalyze")
    public InspectionViews.Inspection reanalyze(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionReviewService.reanalyze(inspectionId);
    }
}
