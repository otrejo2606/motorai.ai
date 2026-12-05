package ai.motoria.partner.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.partner.dto.PartnerAppointmentResponse;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.service.PartnerPortalService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.time.LocalDate;
import java.util.List;

/**
 * Partner operator view (role PARTNER): their partners and the appointments of a day. Check-in, capture and the end of
 * the session go through /inspections (F2 design D10).
 */
@Path("/partner-portal")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("PARTNER")
public class PartnerPortalResource {

    @Inject
    PartnerPortalService partnerPortalService;

    @GET
    @Path("/partners")
    public List<PartnerResponse> partners() {
        return partnerPortalService.myPartners();
    }

    @GET
    @Path("/appointments")
    public PageResponse<PartnerAppointmentResponse> appointments(@QueryParam("date") LocalDate date,
                                                                 @QueryParam("page") @DefaultValue("0") int page,
                                                                 @QueryParam("size") @DefaultValue("50") int size) {
        return partnerPortalService.appointments(date, page, size);
    }
}
