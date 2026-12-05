package ai.motoria.partner.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.partner.domain.PartnerOffering;
import ai.motoria.partner.dto.AvailabilityResponse;
import ai.motoria.partner.dto.PartnerProfileRequest;
import ai.motoria.partner.dto.PartnerResponse;
import ai.motoria.partner.dto.PartnerSummaryResponse;
import ai.motoria.partner.service.PartnerDirectoryService;
import ai.motoria.partner.service.PartnerRegistrationService;
import io.quarkus.security.Authenticated;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Public directory and availability of ACTIVE partners, and partner self-registration (F2 design D9).
 */
@Path("/partners")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class PartnerResource {

    @Inject
    PartnerDirectoryService partnerDirectoryService;

    @Inject
    PartnerRegistrationService partnerRegistrationService;

    @GET
    @PermitAll
    public PageResponse<PartnerSummaryResponse> list(@QueryParam("province") String province,
                                                     @QueryParam("service") PartnerOffering service,
                                                     @QueryParam("page") @DefaultValue("0") int page,
                                                     @QueryParam("size") @DefaultValue("20") int size) {
        return partnerDirectoryService.listActive(province, service, page, size);
    }

    @GET
    @Path("/{partnerId}/availability")
    @PermitAll
    public AvailabilityResponse availability(@PathParam("partnerId") UUID partnerId, @QueryParam("date") LocalDate date) {
        return partnerDirectoryService.availability(partnerId, date);
    }

    @POST
    @Authenticated
    public Response register(@Valid PartnerProfileRequest request) {
        PartnerResponse response = partnerRegistrationService.register(request);
        return Response.created(URI.create("/partners/" + response.id())).entity(response).build();
    }

    @GET
    @Path("/mine")
    @Authenticated
    public List<PartnerResponse> mine() {
        return partnerRegistrationService.mine();
    }
}
