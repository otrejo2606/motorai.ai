package ai.motoria.payment.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.payment.dto.ChargeResponse;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.service.ChargeService;
import ai.motoria.payment.service.PaymentGateways;
import ai.motoria.payment.service.PaymentQueryService;
import ai.motoria.payment.service.SandboxPaymentService;
import io.quarkus.logging.Log;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Path("/payments")
@Produces(MediaType.APPLICATION_JSON)
public class PaymentResource {

    static final int MAX_WEBHOOK_BYTES = 64 * 1024;

    @Inject
    PaymentQueryService queries;

    @Inject
    SandboxPaymentService sandbox;

    @Inject
    PaymentGateways gateways;

    @Inject
    ChargeService chargeService;

    /** «Mis pagos» (add-integracion-omniabrain 2.1): own charges with the electronic invoice link when present. */
    @GET
    @Path("/charges/mine")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public PageResponse<ChargeResponse> mine(@QueryParam("page") @jakarta.ws.rs.DefaultValue("0") int page,
                                             @QueryParam("size") @jakarta.ws.rs.DefaultValue("20") int size) {
        return queries.mine(page, size);
    }

    @GET
    @Path("/charges/{chargeId}")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public ChargeResponse get(@PathParam("chargeId") UUID chargeId) {
        return queries.get(chargeId);
    }

    /** Development only: simulates the provider's answer (succeed=false simulates a declined card). */
    @POST
    @Path("/charges/{chargeId}/sandbox-complete")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public ChargeResponse sandboxComplete(@PathParam("chargeId") UUID chargeId,
                                          @QueryParam("succeed") @jakarta.ws.rs.DefaultValue("true") boolean succeed) {
        return sandbox.complete(chargeId, succeed);
    }

    /**
     * Provider notifications. Public by necessity; trust comes only from the signature, which is checked before reading
     * anything. Answers 2xx once processed (also for a repeated event) so the provider stops retrying.
     */
    @POST
    @Path("/webhooks/{provider}")
    @PermitAll
    @Consumes(MediaType.WILDCARD)
    public Response webhook(@PathParam("provider") String provider, @Context HttpHeaders headers, byte[] body) {
        PaymentGateway gateway = gateways.active()
                .filter(active -> active.name().equalsIgnoreCase(provider))
                .orElse(null);
        if (gateway == null || body == null || body.length == 0 || body.length > MAX_WEBHOOK_BYTES) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        Map<String, String> flat = new HashMap<>();
        headers.getRequestHeaders().forEach((name, values) -> {
            if (!values.isEmpty()) {
                flat.put(name, values.get(0));
            }
        });
        PaymentGateway.GatewayEvent event;
        try {
            event = gateway.parseWebhook(flat, body);
        } catch (PaymentGateway.InvalidSignatureException exception) {
            Log.warnv("payment.webhook.rejected provider={0}", gateway.name());
            return Response.status(Response.Status.UNAUTHORIZED).build();
        }
        try {
            chargeService.process(gateway.name(), event);
        } catch (PersistenceException exception) {
            if (!UniqueViolations.isUniqueViolation(exception)) {
                throw exception;
            }
            // The same event arrived twice at the same time; the other delivery processed it.
        }
        return Response.noContent().build();
    }
}
