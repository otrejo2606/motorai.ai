package ai.motoria.catalog.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.catalog.dto.DtcCatalogDtos;
import ai.motoria.catalog.service.CatalogDtcService;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.port.ObdProtocol;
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

import java.util.List;
import java.util.UUID;

/**
 * Catalog of OBD trouble codes by make (add-lectura-obd, design D5): search, CSV import with replacement by source and
 * punctual edit. Reading is open to the backoffice; changes are ADMIN only.
 */
@Path("/admin/catalog/dtc-codes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMIN")
public class AdminCatalogDtcResource {

    @Inject
    CatalogDtcService dtcService;

    /**
     * @param make make code of the catalog, or "-" for the generic OBD-II codes only
     */
    @GET
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public PageResponse<DtcCatalogDtos.DtcCodeView> search(@QueryParam("q") String text,
                                                          @QueryParam("make") String make,
                                                          @QueryParam("protocol") ObdProtocol protocol,
                                                          @QueryParam("source") String source,
                                                          @QueryParam("active") Boolean active,
                                                          @QueryParam("page") @DefaultValue("0") int page,
                                                          @QueryParam("size") @DefaultValue("20") int size) {
        return dtcService.search(text, make, protocol, source, active, page, size);
    }

    @GET
    @Path("/sources")
    @RolesAllowed({"ADMIN", "BACKOFFICE"})
    public List<String> sources() {
        return dtcService.sources();
    }

    /** Bulk load (CSV import of the backoffice): all rows or none. */
    @Audited
    @POST
    @Path("/import")
    public DtcCatalogDtos.ImportResult importCodes(@Valid @NotNull DtcCatalogDtos.ImportDtcCodes request) {
        return dtcService.importAll(request);
    }

    @Audited
    @PUT
    @Path("/{id}")
    public DtcCatalogDtos.DtcCodeView update(@PathParam("id") UUID id, @Valid @NotNull DtcCatalogDtos.UpdateDtcCode request) {
        return dtcService.update(id, request);
    }
}
