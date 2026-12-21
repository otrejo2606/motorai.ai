package ai.motoria.assistedsale.rest;

import ai.motoria.assistedsale.dto.AssistedSaleViews;
import ai.motoria.assistedsale.service.AssistedSaleService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-plan-maestro-comercial D6: public terms, seller requests, and only ADMIN confirms a closing (it moves money). */
@QuarkusTest
class AssistedSaleResourcesTest {

    private static final String CLOSE = "{\"finalPrice\":20000,\"currency\":\"USD\",\"evidence\":\"Escritura 45\"}";

    @InjectMock
    AssistedSaleService service;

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
        when(jwt.getSubject()).thenReturn("11111111-1111-4111-8111-000000000002");
    }

    @Test
    void theTermsArePublic() {
        AssistedSaleViews.Rate rate = new AssistedSaleViews.Rate(new BigDecimal("0.01"), new BigDecimal("100"),
                new BigDecimal("500"));
        when(service.terms()).thenReturn(new AssistedSaleViews.Terms(true, "2026-12-21", "USD", 30,
                new BigDecimal("29"), rate, rate, new BigDecimal("505")));
        given().when().get("/assisted-sales/terms").then().statusCode(200).body("version", equalTo("2026-12-21"))
                .body("attributionDays", equalTo(30));
    }

    @Test
    void askingNeedsASellerSession() {
        given().contentType("application/json").body("{\"listingId\":\"" + UUID.randomUUID()
                        + "\",\"termsVersion\":\"2026-12-21\",\"accepted\":true}")
                .when().post("/assisted-sales").then().statusCode(401);
        verify(service, never()).request(any(), any());
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void aSellerCannotUseTheBackoffice() {
        given().when().get("/backoffice/assisted-sales").then().statusCode(403);
        given().contentType("application/json").body(CLOSE)
                .when().post("/backoffice/assisted-sales/" + UUID.randomUUID() + "/close").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void onlyAnAdminConfirmsAClosing() {
        given().contentType("application/json").body(CLOSE)
                .when().post("/backoffice/assisted-sales/" + UUID.randomUUID() + "/close").then().statusCode(403);
        verify(service, never()).close(any(), any(), any());
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void aClosingNeedsPriceCurrencyAndEvidence() {
        given().contentType("application/json").body("{\"finalPrice\":20000,\"currency\":\"EUR\",\"evidence\":\"x\"}")
                .when().post("/backoffice/assisted-sales/" + UUID.randomUUID() + "/close").then().statusCode(400);
        given().contentType("application/json").body("{\"finalPrice\":20000,\"currency\":\"USD\"}")
                .when().post("/backoffice/assisted-sales/" + UUID.randomUUID() + "/close").then().statusCode(400);
        verify(service, never()).close(any(), any(), any());
    }
}
