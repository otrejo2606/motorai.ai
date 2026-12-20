package ai.motoria.messaging.integration;

import ai.motoria.messaging.service.WhatsAppSettings;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.logging.Log;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import java.net.http.HttpClient;
import java.time.Duration;

/** Chooses the {@link WhatsAppGateway} from motoria.whatsapp.gateway ("stub" or "cloud-api"). */
@ApplicationScoped
public class WhatsAppGatewayProducer {

    @Produces
    @ApplicationScoped
    WhatsAppGateway whatsAppGateway(WhatsAppSettings settings, StubWhatsAppGateway stub, ObjectMapper mapper) {
        if (!CloudApiWhatsAppGateway.NAME.equalsIgnoreCase(settings.gateway())) {
            return stub;
        }
        CloudApiWhatsAppGateway cloud = new CloudApiWhatsAppGateway(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build(), mapper, settings.graphUrl(),
                settings.apiVersion(), settings.phoneNumberId(), settings.accessToken());
        if (!cloud.configured()) {
            Log.warn("whatsapp.gateway cloud-api without phone number id or access token: messages will fail");
        }
        return cloud;
    }
}
