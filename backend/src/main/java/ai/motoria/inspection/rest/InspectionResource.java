package ai.motoria.inspection.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.inspection.dto.InspectionReport;
import ai.motoria.inspection.dto.InspectionRequests;
import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.service.ChecklistService;
import ai.motoria.inspection.service.InspectionCaptureService;
import ai.motoria.inspection.service.InspectionReportService;
import ai.motoria.inspection.service.InspectionRequestService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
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

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Seller, partner operator and public endpoints of the inspection (F2 design D9).
 */
@Path("/inspections")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class InspectionResource {

    @Inject
    InspectionRequestService inspectionRequestService;

    @Inject
    InspectionCaptureService inspectionCaptureService;

    @Inject
    InspectionReportService inspectionReportService;

    @Inject
    ChecklistService checklistService;

    // ---------- Seller ----------

    @GET
    @Path("/options")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public InspectionViews.Options options(@QueryParam("listingId") UUID listingId) {
        return inspectionRequestService.options(listingId);
    }

    @POST
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public Response create(@Valid InspectionRequests.CreateInspection request) {
        InspectionViews.Inspection response = inspectionRequestService.create(request);
        return Response.created(URI.create("/inspections/" + response.id())).entity(response).build();
    }

    @GET
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public PageResponse<InspectionViews.Summary> listMine(@QueryParam("listingId") UUID listingId,
                                                         @QueryParam("page") @DefaultValue("0") int page,
                                                         @QueryParam("size") @DefaultValue("20") int size) {
        return inspectionRequestService.listMine(listingId, page, size);
    }

    @GET
    @Path("/checklist")
    @Authenticated
    public List<InspectionViews.ChecklistItem> checklist(@QueryParam("country") @DefaultValue("CR") String country) {
        return checklistService.list(country, false);
    }

    @GET
    @Path("/{inspectionId}")
    @RolesAllowed({"SELLER", "DEALER", "PARTNER", "BACKOFFICE", "ADMIN"})
    public InspectionViews.Inspection get(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionRequestService.get(inspectionId);
    }

    @POST
    @Path("/{inspectionId}/appointment")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public InspectionViews.Inspection book(@PathParam("inspectionId") UUID inspectionId,
                                           @Valid InspectionRequests.BookAppointment request) {
        return inspectionRequestService.book(inspectionId, request);
    }

    @DELETE
    @Path("/{inspectionId}/appointment")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public InspectionViews.Inspection cancelAppointment(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionRequestService.cancelAppointment(inspectionId);
    }

    @POST
    @Path("/{inspectionId}/cancel")
    @RolesAllowed({"SELLER", "DEALER", "ADMIN"})
    public InspectionViews.Inspection cancel(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionRequestService.cancel(inspectionId);
    }

    // ---------- Partner operator ----------

    @POST
    @Path("/{inspectionId}/check-in")
    @RolesAllowed("PARTNER")
    public InspectionViews.Inspection checkIn(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionCaptureService.checkIn(inspectionId);
    }

    @POST
    @Path("/{inspectionId}/no-show")
    @RolesAllowed("PARTNER")
    public InspectionViews.Inspection noShow(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionCaptureService.noShow(inspectionId);
    }

    @GET
    @Path("/{inspectionId}/capture")
    @RolesAllowed("PARTNER")
    public InspectionViews.CaptureSession capture(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionCaptureService.session(inspectionId);
    }

    @PUT
    @Path("/{inspectionId}/captured-photos/{slot}")
    @RolesAllowed("PARTNER")
    public InspectionViews.CaptureSession capturePhoto(@PathParam("inspectionId") UUID inspectionId,
                                                       @PathParam("slot") String slot,
                                                       @Valid InspectionRequests.CapturePhoto request) {
        return inspectionCaptureService.capturePhoto(inspectionId, slot, request);
    }

    @PUT
    @Path("/{inspectionId}/checklist")
    @RolesAllowed("PARTNER")
    public InspectionViews.CaptureSession saveChecklist(@PathParam("inspectionId") UUID inspectionId,
                                                        @Valid InspectionRequests.SaveChecklist request) {
        return inspectionCaptureService.saveChecklist(inspectionId, request);
    }

    @POST
    @Path("/{inspectionId}/capture-complete")
    @RolesAllowed("PARTNER")
    public InspectionViews.Inspection completeCapture(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionCaptureService.completeCapture(inspectionId);
    }

    // ---------- Report (public with an active certificate; seller and backoffice always) ----------

    @GET
    @Path("/{inspectionId}/report")
    @PermitAll
    public InspectionReport report(@PathParam("inspectionId") UUID inspectionId) {
        return inspectionReportService.report(inspectionId);
    }

    @GET
    @Path("/{inspectionId}/report.pdf")
    @PermitAll
    @Produces({"application/pdf", MediaType.APPLICATION_JSON})
    public Response reportPdf(@PathParam("inspectionId") UUID inspectionId,
                              @QueryParam("language") @DefaultValue("es") String language) {
        byte[] pdf = inspectionReportService.pdf(inspectionId, language);
        return Response.ok(pdf, "application/pdf")
                .header("Content-Disposition", "inline; filename=motoria-inspection-" + inspectionId + ".pdf")
                .header("Cache-Control", "no-store")
                .build();
    }
}
