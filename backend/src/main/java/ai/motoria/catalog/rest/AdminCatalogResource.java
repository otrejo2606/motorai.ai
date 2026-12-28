package ai.motoria.catalog.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.catalog.dto.CatalogRequests;
import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.service.CatalogAdminService;
import ai.motoria.catalog.service.CatalogCsvImportService;
import ai.motoria.catalog.service.CatalogMakeLogoService;
import ai.motoria.catalog.service.CatalogPendingService;
import ai.motoria.common.dto.PageResponse;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.UUID;

/**
 * Maintenance of the catalog and inbox of pending names (add-catalogo-vehiculos, design D5 and D7). ADMIN only; the
 * audit columns record who created, renamed, deactivated or decided each entry.
 */
@Path("/admin/catalog")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class AdminCatalogResource {

    @Inject
    CatalogAdminService adminService;

    @Inject
    CatalogCsvImportService importService;

    @Inject
    CatalogPendingService pendingService;

    @Inject
    CatalogMakeLogoService logoService;

    @GET
    @Path("/makes")
    public List<CatalogViews.MakeView> makes(@QueryParam("activeOnly") @DefaultValue("false") boolean activeOnly) {
        return adminService.listMakes(activeOnly);
    }

    @Audited
    @POST
    @Path("/makes")
    public Response createMake(@Valid @NotNull CatalogRequests.CreateMake request) {
        return Response.status(Response.Status.CREATED).entity(adminService.createMake(request)).build();
    }

    @Audited
    @PUT
    @Path("/makes/{code}/name")
    public CatalogViews.MakeView renameMake(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                            @Valid @NotNull CatalogRequests.Rename request) {
        return adminService.renameMake(code, request);
    }

    @Audited
    @PUT
    @Path("/makes/{code}/active")
    public CatalogViews.MakeView setMakeActive(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                               @Valid @NotNull CatalogRequests.SetActive request) {
        return adminService.setMakeActive(code, request);
    }

    /** add-logos-marcas: uploads or replaces the logo of a make (SVG, PNG or WEBP of at most 200 KB) and shows it. */
    @Audited
    @PUT
    @Path("/makes/{code}/logo")
    public CatalogViews.MakeView uploadLogo(@PathParam("code") @Pattern(regexp = CatalogCodeParam.MAKE) @Size(max = 40) String code,
                                            @Valid @NotNull CatalogRequests.UploadLogo request) {
        return logoService.upload(code, request);
    }

    /** add-logos-marcas: removes the logo of a make; the portal shows only its name. */
    @Audited
    @DELETE
    @Path("/makes/{code}/logo")
    public CatalogViews.MakeView removeLogo(@PathParam("code") @Pattern(regexp = CatalogCodeParam.MAKE) @Size(max = 40) String code) {
        return logoService.remove(code);
    }

    /** add-logos-marcas: shows or withdraws the logo of a make without deleting the file. */
    @Audited
    @PUT
    @Path("/makes/{code}/logo/enabled")
    public CatalogViews.MakeView setLogoEnabled(@PathParam("code") @Pattern(regexp = CatalogCodeParam.MAKE) @Size(max = 40) String code,
                                                @Valid @NotNull CatalogRequests.SetLogoEnabled request) {
        return logoService.setEnabled(code, request);
    }

    @GET
    @Path("/makes/{code}/models")
    public List<CatalogViews.ModelView> models(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                               @QueryParam("activeOnly") @DefaultValue("false") boolean activeOnly) {
        return adminService.listModels(code, activeOnly);
    }

    @Audited
    @POST
    @Path("/models")
    public Response createModel(@Valid @NotNull CatalogRequests.CreateModel request) {
        return Response.status(Response.Status.CREATED).entity(adminService.createModel(request)).build();
    }

    @Audited
    @PUT
    @Path("/models/{code}/name")
    public CatalogViews.ModelView renameModel(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                              @Valid @NotNull CatalogRequests.Rename request) {
        return adminService.renameModel(code, request);
    }

    @Audited
    @PUT
    @Path("/models/{code}/active")
    public CatalogViews.ModelView setModelActive(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                                 @Valid @NotNull CatalogRequests.SetActive request) {
        return adminService.setModelActive(code, request);
    }

    @GET
    @Path("/models/{code}/versions")
    public List<CatalogViews.VersionView> versions(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                                   @QueryParam("activeOnly") @DefaultValue("false")
                                                   boolean activeOnly) {
        return adminService.listVersions(code, activeOnly);
    }

    @Audited
    @POST
    @Path("/versions")
    public Response createVersion(@Valid @NotNull CatalogRequests.CreateVersion request) {
        return Response.status(Response.Status.CREATED).entity(adminService.createVersion(request)).build();
    }

    @Audited
    @PUT
    @Path("/versions/{code}/name")
    public CatalogViews.VersionView renameVersion(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                                  @Valid @NotNull CatalogRequests.Rename request) {
        return adminService.renameVersion(code, request);
    }

    @Audited
    @PUT
    @Path("/versions/{code}/active")
    public CatalogViews.VersionView setVersionActive(@PathParam("code") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 160) String code,
                                                     @Valid @NotNull CatalogRequests.SetActive request) {
        return adminService.setVersionActive(code, request);
    }

    /** CSV import of versions; the report lists every rejected line. */
    @Audited
    @POST
    @Path("/versions/import")
    public CatalogViews.ImportReport importVersions(@Valid @NotNull CatalogRequests.ImportVersions request) {
        return importService.importVersions(request);
    }

    @GET
    @Path("/pending")
    public PageResponse<CatalogViews.PendingView> pending(@QueryParam("status") String status,
                                                          @QueryParam("page") @DefaultValue("0") int page,
                                                          @QueryParam("size") @DefaultValue("20") int size) {
        return pendingService.list(status, page, size);
    }

    @GET
    @Path("/pending/{id}/listings")
    public List<UUID> pendingListings(@PathParam("id") UUID id) {
        return pendingService.listings(id);
    }

    @Audited
    @POST
    @Path("/pending/{id}/decision")
    public CatalogViews.PendingView decide(@PathParam("id") UUID id,
                                           @Valid @NotNull CatalogRequests.DecidePending request) {
        return pendingService.decide(id, request);
    }
}
