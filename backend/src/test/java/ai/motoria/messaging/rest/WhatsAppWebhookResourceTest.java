package ai.motoria.messaging.rest;

import ai.motoria.messaging.integration.WebhookPayloads;
import ai.motoria.messaging.integration.WebhookSignature;
import ai.motoria.messaging.service.ConversationService;
import ai.motoria.messaging.service.WebhookService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-whatsapp-asistente D2/D10: the handshake trusts only the verify token, notifications only the signature, and the
 * backoffice endpoints need a staff role.
 */
@QuarkusTest
class WhatsAppWebhookResourceTest {

    private static final String SECRET = "test-app-secret";

    @InjectMock
    WebhookService webhookService;

    @InjectMock
    ConversationService conversationService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ValueCommands<String, Long> values = mock(ValueCommands.class);
        KeyCommands<String> keys = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(values);
        when(redisDataSource.key()).thenReturn(keys);
        when(values.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    @Test
    void theHandshakeEchoesTheChallengeOnlyWithTheVerifyToken() {
        given().queryParam("hub.mode", "subscribe").queryParam("hub.verify_token", "test-verify-token")
                .queryParam("hub.challenge", "1158201444")
                .when().get("/whatsapp/webhook").then().statusCode(200).body(equalTo("1158201444"));
        given().queryParam("hub.mode", "subscribe").queryParam("hub.verify_token", "wrong")
                .queryParam("hub.challenge", "1158201444")
                .when().get("/whatsapp/webhook").then().statusCode(403);
    }

    @Test
    void anUnsignedOrBadlySignedNotificationIsRejectedBeforeProcessing() {
        String body = "{\"object\":\"whatsapp_business_account\",\"entry\":[]}";
        given().body(body).when().post("/whatsapp/webhook").then().statusCode(401);
        given().header("X-Hub-Signature-256", WebhookSignature.sign("other", body.getBytes(StandardCharsets.UTF_8)))
                .body(body).when().post("/whatsapp/webhook").then().statusCode(401);
        verify(webhookService, never()).process(any());
    }

    @Test
    void aSignedNotificationIsProcessed() {
        String body = """
                {"object":"whatsapp_business_account","entry":[{"changes":[{"field":"messages","value":{
                "contacts":[{"profile":{"name":"Ana"},"wa_id":"50688887777"}],
                "messages":[{"from":"50688887777","id":"wamid.A","timestamp":"1766200000","type":"text",
                "text":{"body":"Hola"}}]}}]}]}""";
        given().header("X-Hub-Signature-256", WebhookSignature.sign(SECRET, body.getBytes(StandardCharsets.UTF_8)))
                .contentType("application/json").body(body)
                .when().post("/whatsapp/webhook").then().statusCode(200);
        ArgumentCaptor<WebhookPayloads.Batch> batch = ArgumentCaptor.forClass(WebhookPayloads.Batch.class);
        verify(webhookService).process(batch.capture());
        assertEquals("wamid.A", batch.getValue().messages().get(0).messageId());
    }

    @Test
    void theBackofficeNeedsAStaffRole() {
        given().when().get("/backoffice/whatsapp/conversations").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void aSellerCannotReadConversations() {
        given().when().get("/backoffice/whatsapp/conversations/" + UUID.randomUUID()).then().statusCode(403);
        verify(conversationService, never()).get(any(), any());
    }
}
