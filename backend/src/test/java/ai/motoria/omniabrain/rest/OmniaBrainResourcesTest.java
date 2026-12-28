package ai.motoria.omniabrain.rest;

import ai.motoria.omniabrain.dto.OmniaBrainRequests;
import ai.motoria.omniabrain.service.InboundWebhookService;
import ai.motoria.omniabrain.service.OmniaBrainBackofficeService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-integracion-omniabrain: the public webhook maps each outcome to its status; the backoffice needs staff roles. */
@QuarkusTest
class OmniaBrainResourcesTest {

    @InjectMock
    InboundWebhookService webhooks;

    @InjectMock
    OmniaBrainBackofficeService backoffice;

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
    void webhookOutcomesMapToHttpStatuses() {
        when(webhooks.receive(any(), any())).thenReturn(new InboundWebhookService.Result(
                InboundWebhookService.Status.UNAUTHORIZED, "REJECTED_SIGNATURE"));
        given().body("{}").when().post("/integrations/omniabrain/webhook").then().statusCode(401)
                .body("outcome", equalTo("REJECTED_SIGNATURE"));
        when(webhooks.receive(any(), any())).thenReturn(new InboundWebhookService.Result(
                InboundWebhookService.Status.CONFLICT, "REJECTED_STATE"));
        given().body("{}").when().post("/integrations/omniabrain/webhook").then().statusCode(409);
        when(webhooks.receive(any(), any())).thenReturn(new InboundWebhookService.Result(
                InboundWebhookService.Status.OK, "DUPLICATE"));
        given().body("{}").when().post("/integrations/omniabrain/webhook").then().statusCode(200)
                .body("outcome", equalTo("DUPLICATE"));
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void aSellerCannotSeeTheIntegration() {
        given().when().get("/backoffice/integrations/omniabrain/status").then().statusCode(403);
        verify(backoffice, never()).status();
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void onlyAnAdminRecordsPaymentsOrContractsByHand() {
        given().contentType("application/json").body("{}")
                .when().post("/backoffice/integrations/omniabrain/charges/" + UUID.randomUUID() + "/mark-paid")
                .then().statusCode(403);
        given().contentType("application/json").body("{\"contractRef\":\"CT-1\",\"status\":\"ACTIVE\"}")
                .when().put("/backoffice/integrations/omniabrain/contracts/" + UUID.randomUUID())
                .then().statusCode(403);
        verify(backoffice, never()).markChargePaid(any(), any(OmniaBrainRequests.MarkChargePaid.class));
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void aPaymentRecordedByHandNeedsItsReference() {
        UUID charge = UUID.randomUUID();
        given().contentType("application/json").body("{\"invoiceKey\":\"506\",\"note\":\"Pago\"}")
                .when().post("/backoffice/integrations/omniabrain/charges/" + charge + "/mark-paid")
                .then().statusCode(400);
        given().contentType("application/json").body("{\"paymentReference\":\"  \"}")
                .when().post("/backoffice/integrations/omniabrain/charges/" + charge + "/mark-paid")
                .then().statusCode(400);
        verify(backoffice, never()).markChargePaid(any(), any(OmniaBrainRequests.MarkChargePaid.class));

        when(backoffice.markChargePaid(any(), any())).thenReturn("PAID");
        given().contentType("application/json").body("{\"paymentReference\":\"SINPE-2026-0001\"}")
                .when().post("/backoffice/integrations/omniabrain/charges/" + charge + "/mark-paid")
                .then().statusCode(200).body("outcome", equalTo("PAID"));
    }
}
