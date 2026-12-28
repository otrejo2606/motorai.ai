package ai.motoria.payment.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.persistence.UniqueViolations;
import ai.motoria.payment.dto.ChargeResponse;
import ai.motoria.payment.dto.CheckoutFormResponse;
import ai.motoria.payment.integration.PaymentGateway;
import ai.motoria.payment.service.ChargeService;
import ai.motoria.payment.service.HostedCheckoutService;
import ai.motoria.payment.service.PaymentSettings;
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

import java.net.URI;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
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

    @Inject
    HostedCheckoutService hostedCheckout;

    @Inject
    PaymentSettings settings;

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

    /**
     * Signed fields of a form-POST checkout (add-pagos-cybersource D2), built fresh for each attempt. POST because each
     * call creates a new transaction id; the payer's browser posts them to the provider (never through Motoria).
     */
    @Audited
    @POST
    @Path("/charges/{chargeId}/checkout-form")
    @RolesAllowed({"BUYER", "SELLER", "DEALER", "PARTNER", "NOTARY", "BACKOFFICE", "ADMIN"})
    public CheckoutFormResponse checkoutForm(@PathParam("chargeId") UUID chargeId,
                                             @QueryParam("lang") @jakarta.ws.rs.DefaultValue("es") String language) {
        return hostedCheckout.form(chargeId, language);
    }

    /**
     * Response of the provider through the payer's browser (receipt or cancel page). Public by necessity. Its signature
     * is verified, but it only chooses the result page: the charge changes only with the server-to-server notification
     * or the reconciliation lookup (add-pagos-cybersource D4). Always answers with a redirect to the portal.
     */
    @Audited
    @POST
    @Path("/returns/{provider}")
    @PermitAll
    @Consumes(MediaType.WILDCARD)
    public Response browserReturn(@PathParam("provider") String provider, @Context HttpHeaders headers, byte[] body) {
        Optional<PaymentGateway.BrowserReturn> result = Optional.empty();
        PaymentGateway gateway = gateways.forNotifications(provider).orElse(null);
        if (gateway != null && body != null && body.length > 0 && body.length <= MAX_WEBHOOK_BYTES) {
            try {
                result = gateway.parseBrowserReturn(flatten(headers), body);
            } catch (RuntimeException exception) {
                result = Optional.empty();
            }
        }
        if (result.isEmpty()) {
            Log.warnv("payment.return.rejected provider={0}", provider);
            return Response.seeOther(URI.create(settings.portalUrl("/mis-pagos"))).build();
        }
        PaymentGateway.BrowserReturn value = result.get();
        return Response.seeOther(URI.create(settings.returnUrl(value.chargeId()) + "?resultado="
                + value.outcome().name().toLowerCase(Locale.ROOT))).build();
    }

    /** Development only: simulates the provider's answer (succeed=false simulates a declined card). */
    @Audited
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
    @Audited
    @POST
    @Path("/webhooks/{provider}")
    @PermitAll
    @Consumes(MediaType.WILDCARD)
    public Response webhook(@PathParam("provider") String provider, @Context HttpHeaders headers, byte[] body) {
        // Not only the active provider: a charge opened with the previous one still notifies here (see
        // PaymentGateways#forNotifications). The signature is verified by that provider's own gateway.
        PaymentGateway gateway = gateways.forNotifications(provider).orElse(null);
        if (gateway == null || body == null || body.length == 0 || body.length > MAX_WEBHOOK_BYTES) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        PaymentGateway.GatewayEvent event;
        try {
            event = gateway.parseWebhook(flatten(headers), body);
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

    private static Map<String, String> flatten(HttpHeaders headers) {
        Map<String, String> flat = new HashMap<>();
        headers.getRequestHeaders().forEach((name, values) -> {
            if (!values.isEmpty()) {
                flat.put(name, values.get(0));
            }
        });
        return flat;
    }
}
