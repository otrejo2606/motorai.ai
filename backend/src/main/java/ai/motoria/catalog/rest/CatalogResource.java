package ai.motoria.catalog.rest;

import ai.motoria.catalog.dto.CatalogViews;
import ai.motoria.catalog.service.CatalogQueryService;
import ai.motoria.catalog.service.CatalogWmiService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Locale;

/**
 * Public reads of the active catalog (add-catalogo-vehiculos, design D7): the dependent lists of the sell portal and of
 * the search, and the reading of a VIN. Open to anyone (the data is public, the same as NHTSA vPIC) and cached; the
 * global rate limit applies.
 */
@Path("/catalog")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
public class CatalogResource {

    @Inject
    CatalogQueryService queryService;

    @Inject
    CatalogWmiService wmiService;

    /** Active makes; {@code vehicleType} keeps the makes of that type. */
    @GET
    @Path("/makes")
    public List<CatalogViews.MakeView> makes(@QueryParam("vehicleType") @Pattern(regexp = CatalogCodeParam.VEHICLE_TYPE) String vehicleType) {
        List<CatalogViews.MakeView> makes = queryService.activeMakes();
        if (vehicleType == null || vehicleType.isBlank()) {
            return makes;
        }
        String wanted = vehicleType.trim().toUpperCase(Locale.ROOT);
        return makes.stream().filter(make -> make.vehicleTypes().contains(wanted)).toList();
    }

    /** Active models of a make (empty for an unknown make). */
    @GET
    @Path("/makes/{makeCode}/models")
    public List<CatalogViews.ModelView> models(@PathParam("makeCode") @Pattern(regexp = CatalogCodeParam.MAKE) @Size(max = 40) String makeCode) {
        return queryService.activeModels(makeCode);
    }

    /** Active versions of a model; {@code year} keeps the versions sold that year. */
    @GET
    @Path("/models/{modelCode}/versions")
    public List<CatalogViews.VersionView> versions(@PathParam("modelCode") @Pattern(regexp = CatalogCodeParam.CODE) @Size(max = 120) String modelCode,
                                                   @QueryParam("year") @Min(1900) @Max(2100) Integer year) {
        return CatalogQueryService.forYear(queryService.activeVersions(modelCode), year);
    }

    /** What the VIN (or its first 3 characters) says about the make; {@code make} is checked against it. */
    @GET
    @Path("/vin/{vin}")
    public CatalogViews.VinSuggestionView vin(@PathParam("vin") @Pattern(regexp = CatalogCodeParam.VIN) String vin,
                                                @QueryParam("make") @Pattern(regexp = CatalogCodeParam.MAKE) @Size(max = 40) String make) {
        return wmiService.suggest(vin, make);
    }
}
