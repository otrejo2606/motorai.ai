package ai.motoria.messaging.rest;

import ai.motoria.messaging.integration.WebhookPayloads;
import ai.motoria.messaging.integration.WebhookSignature;
import ai.motoria.messaging.service.WebhookService;
import ai.motoria.messaging.service.WhatsAppSettings;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.io.IOException;

/**
 * Webhook of the WhatsApp Cloud API (add-whatsapp-asistente, design D2). Public by necessity: the subscription
 * handshake trusts only the verify token, and each notification only the {@code X-Hub-Signature-256} of the raw body
 * with the app secret, checked before reading anything. Answers 200 once processed (also for repeated messages) so Meta
 * stops retrying.
 */
@Path("/whatsapp/webhook")
@PermitAll
public class WhatsAppWebhookResource {

    static final int MAX_BYTES = 1024 * 1024;

    @Inject
    WhatsAppSettings settings;

    @Inject
    WebhookService webhookService;

    @Inject
    ObjectMapper mapper;

    /** Meta calls this once when the webhook is configured; it must echo the challenge. */
    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response verify(@QueryParam("hub.mode") String mode, @QueryParam("hub.verify_token") String token,
                           @QueryParam("hub.challenge") String challenge) {
        if (!"subscribe".equals(mode) || challenge == null || challenge.isBlank() || challenge.length() > 200
                || !WebhookSignature.sameToken(settings.verifyToken(), token)) {
            Log.warn("whatsapp.webhook.handshake.rejected");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        return Response.ok(challenge, MediaType.TEXT_PLAIN).build();
    }

    @POST
    @Consumes(MediaType.WILDCARD)
    public Response receive(@HeaderParam("X-Hub-Signature-256") String signature, byte[] body) {
        if (body == null || body.length == 0 || body.length > MAX_BYTES) {
            return Response.status(Response.Status.BAD_REQUEST).build();
        }
        if (!WebhookSignature.valid(settings.appSecret(), body, signature)) {
            Log.warn("whatsapp.webhook.signature.rejected");
            return Response.status(Response.Status.UNAUTHORIZED).build();
        }
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (IOException exception) {
            return Response.status(Response.Status.BAD_REQUEST).build();
        }
        webhookService.process(WebhookPayloads.parse(root));
        return Response.ok().build();
    }
}
