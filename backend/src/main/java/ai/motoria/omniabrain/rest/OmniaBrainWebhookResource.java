package ai.motoria.omniabrain.rest;

import ai.motoria.common.audit.Audited;
import ai.motoria.omniabrain.service.InboundWebhookService;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.HashMap;
import java.util.Map;

/**
 * Webhooks of OmniaBrain (add-integracion-omniabrain, design D7). Public by necessity: trust comes only from the
 * HMAC-SHA256 signature and the time window, checked before reading anything. Answers 200 once processed (also for a
 * repeated event) so OmniaBrain stops retrying; 401 bad signature or stale, 400 invalid, 409 invalid transition, 422
 * unknown reference. 404 while the integration is disabled.
 */
@Path("/integrations/omniabrain/webhook")
@PermitAll
public class OmniaBrainWebhookResource {

    @Inject
    InboundWebhookService webhooks;

    @Audited
    @POST
    @Consumes(MediaType.WILDCARD)
    @Produces(MediaType.APPLICATION_JSON)
    public Response receive(@Context HttpHeaders headers, byte[] body) {
        Map<String, String> flat = new HashMap<>();
        headers.getRequestHeaders().forEach((name, values) -> {
            if (!values.isEmpty()) {
                flat.put(name, values.get(0));
            }
        });
        InboundWebhookService.Result result = webhooks.receive(flat, body);
        int status = switch (result.status()) {
            case OK -> 200;
            case NOT_FOUND -> 404;
            case UNAUTHORIZED -> 401;
            case BAD_REQUEST -> 400;
            case CONFLICT -> 409;
            case UNPROCESSABLE -> 422;
        };
        return Response.status(status).entity(Map.of("outcome", result.outcome())).build();
    }
}
