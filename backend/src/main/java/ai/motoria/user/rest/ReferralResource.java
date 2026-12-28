package ai.motoria.user.rest;

import ai.motoria.user.dto.ReferralViews.AttachReferral;
import ai.motoria.user.dto.ReferralViews.Referral;
import ai.motoria.user.service.ReferralService;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/** The signed-in person's referral code and the code that invited them (add-captacion-mercado D7). */
@Path("/me/referral")
@Produces(MediaType.APPLICATION_JSON)
@Authenticated
public class ReferralResource {

    @Inject
    ReferralService referralService;

    @GET
    public Referral mine() {
        return referralService.mine();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public void attach(@Valid @NotNull AttachReferral request) {
        referralService.attach(request.code());
    }
}
