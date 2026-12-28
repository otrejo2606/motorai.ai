package ai.motoria.messaging.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.http.HttpClient;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-whatsapp-asistente D1: request bodies of the Cloud API and reading of its answers (no network). */
class CloudApiWhatsAppGatewayTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void textAndTemplatePayloadsFollowTheCloudApi() {
        JsonNode text = CloudApiWhatsAppGateway.textPayload(mapper, "50688887777", "Hola");
        assertEquals("whatsapp", text.path("messaging_product").asText());
        assertEquals("text", text.path("type").asText());
        assertEquals("Hola", text.path("text").path("body").asText());

        JsonNode template = CloudApiWhatsAppGateway.templatePayload(mapper, "50688887777",
                new WhatsAppGateway.TemplateMessage("motoria_verificacion_estado", "es", List.of("Informe listo")));
        assertEquals("template", template.path("type").asText());
        assertEquals("motoria_verificacion_estado", template.path("template").path("name").asText());
        assertEquals("es", template.path("template").path("language").path("code").asText());
        JsonNode parameter = template.path("template").path("components").path(0).path("parameters").path(0);
        assertEquals("text", parameter.path("type").asText());
        assertEquals("Informe listo", parameter.path("text").asText());
    }

    @Test
    void readsTheMessageIdAndTheErrorCode() throws Exception {
        assertEquals("wamid.1", CloudApiWhatsAppGateway.messageId(
                mapper.readTree("{\"messages\":[{\"id\":\"wamid.1\"}]}")));
        assertThrows(WhatsAppSendException.class, () -> CloudApiWhatsAppGateway.messageId(mapper.readTree("{}")));
        assertEquals("131047", CloudApiWhatsAppGateway.errorCode(
                mapper.readTree("{\"error\":{\"code\":131047}}"), 400));
        assertEquals("HTTP_500", CloudApiWhatsAppGateway.errorCode(mapper.readTree("{}"), 500));
    }

    @Test
    void withoutCredentialsItIsNotConfiguredAndDoesNotCallTheNetwork() {
        CloudApiWhatsAppGateway gateway = new CloudApiWhatsAppGateway(HttpClient.newHttpClient(), mapper,
                "https://graph.facebook.com/", "v21.0", "", null);
        assertFalse(gateway.configured());
        WhatsAppSendException exception = assertThrows(WhatsAppSendException.class,
                () -> gateway.sendText("50688887777", "Hola"));
        assertEquals("NOT_CONFIGURED", exception.code());

        CloudApiWhatsAppGateway configured = new CloudApiWhatsAppGateway(HttpClient.newHttpClient(), mapper,
                "https://graph.facebook.com/", "v21.0", "123", "token");
        assertTrue(configured.configured());
        assertEquals("https://graph.facebook.com/v21.0/123/messages", configured.endpoint());
    }

    @Test
    void theStubKeepsWhatItSends() {
        StubWhatsAppGateway stub = new StubWhatsAppGateway();
        String id = stub.sendText("50688887777", "Hola").providerMessageId();
        stub.sendTemplate("50688887777", new WhatsAppGateway.TemplateMessage("t", "es", List.of("x")));
        assertTrue(id.startsWith("wamid.stub-"));
        assertEquals(2, stub.sent().size());
        assertEquals("t", stub.sent().get(1).template());
    }
}
