package ai.motoria.messaging.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** add-whatsapp-asistente D2: messages, button replies and status updates of a Meta notification. */
class WebhookPayloadsTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void readsTextButtonAndMediaMessagesWithTheProfileName() throws Exception {
        String json = """
                {"object":"whatsapp_business_account","entry":[{"id":"1","changes":[{"field":"messages","value":{
                  "messaging_product":"whatsapp","metadata":{"phone_number_id":"123"},
                  "contacts":[{"profile":{"name":"Ana Mora"},"wa_id":"50688887777"}],
                  "messages":[
                    {"from":"50688887777","id":"wamid.A","timestamp":"1766200000","type":"text","text":{"body":"Hola"}},
                    {"from":"50688887777","id":"wamid.B","timestamp":"1766200001","type":"interactive",
                     "interactive":{"type":"button_reply","button_reply":{"id":"b1","title":"Sí"}}},
                    {"from":"50688887777","id":"wamid.C","timestamp":"1766200002","type":"image","image":{"id":"m1"}}
                  ]}}]}]}
                """;
        WebhookPayloads.Batch batch = WebhookPayloads.parse(mapper.readTree(json));

        assertEquals(3, batch.messages().size());
        WebhookPayloads.Inbound first = batch.messages().get(0);
        assertEquals("wamid.A", first.messageId());
        assertEquals("50688887777", first.from());
        assertEquals("Ana Mora", first.profileName());
        assertEquals("Hola", first.text());
        assertEquals(Instant.ofEpochSecond(1766200000L), first.at());
        assertEquals("Sí", batch.messages().get(1).text());
        assertNull(batch.messages().get(2).text());
        assertTrue(batch.statuses().isEmpty());
    }

    @Test
    void readsStatusUpdatesWithTheErrorCode() throws Exception {
        String json = """
                {"object":"whatsapp_business_account","entry":[{"changes":[{"field":"messages","value":{
                  "statuses":[{"id":"wamid.X","status":"delivered","timestamp":"1766200000","recipient_id":"506"},
                              {"id":"wamid.Y","status":"failed","timestamp":"1766200001","recipient_id":"506",
                               "errors":[{"code":131047,"title":"Re-engagement message"}]}]}}]}]}
                """;
        WebhookPayloads.Batch batch = WebhookPayloads.parse(mapper.readTree(json));

        assertEquals(2, batch.statuses().size());
        assertEquals("delivered", batch.statuses().get(0).status());
        assertNull(batch.statuses().get(0).errorCode());
        assertEquals("131047", batch.statuses().get(1).errorCode());
    }

    @Test
    void otherObjectsAreIgnored() throws Exception {
        assertTrue(WebhookPayloads.parse(mapper.readTree("{\"object\":\"page\",\"entry\":[]}")).isEmpty());
        assertTrue(WebhookPayloads.parse(null).isEmpty());
    }
}
