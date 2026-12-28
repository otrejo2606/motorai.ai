package ai.motoria.listing.rest;

import ai.motoria.listing.dto.ListingImportViews.ImportReport;
import ai.motoria.listing.service.ListingImportService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * Dealer inventory upload (add-captacion-mercado D6): a CSV with columns
 * placa,precio,moneda,km,provincia,transmision,titulo,descripcion,negociable. One DRAFT per row.
 */
@Path("/dealer/listings/import")
@Produces(MediaType.APPLICATION_JSON)
public class DealerImportResource {

    @Inject
    ListingImportService listingImportService;

    @POST
    @Consumes({"text/csv", MediaType.TEXT_PLAIN})
    @RolesAllowed({"DEALER", "ADMIN"})
    public ImportReport importCsv(String csv) {
        return listingImportService.importCsv(csv);
    }
}
