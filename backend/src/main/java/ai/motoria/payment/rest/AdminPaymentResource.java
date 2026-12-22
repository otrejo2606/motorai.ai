package ai.motoria.payment.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.payment.domain.ChargeStatus;
import ai.motoria.payment.dto.ChargeResponse;
import ai.motoria.payment.dto.RefundChargeRequest;
import ai.motoria.payment.service.ChargeService;
import ai.motoria.payment.service.PaymentQueryService;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.UUID;

@Path("/admin/payments")
@Produces(MediaType.APPLICATION_JSON)
public class AdminPaymentResource {

    @Inject
    PaymentQueryService queries;

    @Inject
    ChargeService chargeService;

    @GET
    @Path("/charges")
    @RolesAllowed({"BACKOFFICE", "ADMIN"})
    public PageResponse<ChargeResponse> list(@QueryParam("status") ChargeStatus status,
                                             @QueryParam("page") @DefaultValue("0") @Min(0) @Max(10_000) int page,
                                             @QueryParam("size") @DefaultValue("20") @Min(1) @Max(100) int size) {
        return queries.list(status, page, size);
    }

    /** Only the ADMIN gives money back (segregation of duties, ISO 27001 A.5.3). */
    @POST
    @Path("/charges/{chargeId}/refund")
    @RolesAllowed("ADMIN")
    @Audited
    public ChargeResponse refund(@PathParam("chargeId") UUID chargeId, @Valid RefundChargeRequest request) {
        chargeService.refund(chargeId, request.reason());
        // Read again: the provider is called once the decision commits, so the charge may already be REFUNDED.
        return ChargeResponse.of(chargeService.get(chargeId));
    }
}
