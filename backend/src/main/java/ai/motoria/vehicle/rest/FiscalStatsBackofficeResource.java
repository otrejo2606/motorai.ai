package ai.motoria.vehicle.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.vehicle.dto.FiscalStatsViews;
import ai.motoria.vehicle.dto.FiscalStatsViews.GroupBy;
import ai.motoria.vehicle.exception.VehicleErrorCodes;
import ai.motoria.vehicle.service.FiscalStatsService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * Deviation between the market value and the fiscal value (add-valor-fiscal-estadisticas). BACKOFFICE and ADMIN,
 * audited. Aggregates only, with a minimum of samples per group: never a vehicle, a plate or a fiscal value of its own.
 */
@Path("/backoffice/fiscal-values")
@RolesAllowed({"BACKOFFICE", "ADMIN"})
@Produces(MediaType.APPLICATION_JSON)
public class FiscalStatsBackofficeResource {

    static final int MAX_TEXT = 80;

    @Inject
    FiscalStatsService fiscalStatsService;

    @GET
    @Path("/statistics")
    @Audited
    public FiscalStatsViews.Report statistics(@QueryParam("source") @DefaultValue("LISTING") MarketPriceSource source,
                                              @QueryParam("groupBy") @DefaultValue("BRAND_MODEL") GroupBy groupBy,
                                              @QueryParam("country") @DefaultValue("CR") String country,
                                              @QueryParam("brand") String brand,
                                              @QueryParam("model") String model,
                                              @QueryParam("yearFrom") Integer yearFrom,
                                              @QueryParam("yearTo") Integer yearTo,
                                              @QueryParam("bodyType") String bodyType) {
        if (!country.matches("[A-Z]{2}") || tooLong(brand) || tooLong(model) || tooLong(bodyType)
                || invalidYear(yearFrom) || invalidYear(yearTo)
                || yearFrom != null && yearTo != null && yearFrom > yearTo) {
            throw new InvalidRequestException(VehicleErrorCodes.FISCAL_STATS_INVALID_FILTER,
                    "Check the filters: country code, texts up to " + MAX_TEXT + " characters and years 1900–2100 in order");
        }
        return fiscalStatsService.report(country, source, groupBy,
                new FiscalStatsService.Filter(brand, model, yearFrom, yearTo, bodyType));
    }

    private static boolean tooLong(String value) {
        return value != null && value.length() > MAX_TEXT;
    }

    private static boolean invalidYear(Integer year) {
        return year != null && (year < 1900 || year > 2100);
    }
}
