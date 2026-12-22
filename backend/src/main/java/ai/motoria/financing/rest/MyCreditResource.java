package ai.motoria.financing.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.security.DailyQuota;
import ai.motoria.financing.dto.FinancingViews.ApplicationRequest;
import ai.motoria.financing.dto.FinancingViews.ApplicationView;
import ai.motoria.financing.dto.FinancingViews.MyFinancialProfile;
import ai.motoria.financing.dto.FinancingViews.ProfileRequest;
import ai.motoria.financing.service.BuyerProfileService;
import ai.motoria.financing.service.CreditStudyService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.UUID;

/** The buyer's financial profile and their requests to banks (add-estudio-crediticio D3, D5). */
@Path("/me")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class MyCreditResource {

    @Inject
    BuyerProfileService profileService;

    @Inject
    CreditStudyService creditStudyService;

    @GET
    @Path("/financial-profile")
    public MyFinancialProfile profile() {
        return profileService.mine();
    }

    @Audited
    @PUT
    @Path("/financial-profile")
    @Consumes(MediaType.APPLICATION_JSON)
    public MyFinancialProfile save(@Valid @NotNull ProfileRequest request) {
        return profileService.save(request);
    }

    @Audited
    @DELETE
    @Path("/financial-profile")
    public void delete() {
        profileService.delete();
    }

    @GET
    @Path("/credit-applications")
    public List<ApplicationView> applications() {
        return creditStudyService.myApplications();
    }

    @Audited
    @POST
    @DailyQuota(value = "credit-applications", defaultLimit = 10)
    @Path("/credit-applications")
    @Consumes(MediaType.APPLICATION_JSON)
    public ApplicationView apply(@Valid @NotNull ApplicationRequest request) {
        return creditStudyService.apply(request);
    }

    @Audited
    @POST
    @Path("/credit-applications/{id}/withdraw")
    @Consumes(MediaType.WILDCARD)
    public ApplicationView withdraw(@PathParam("id") UUID id) {
        return creditStudyService.withdraw(id);
    }
}
