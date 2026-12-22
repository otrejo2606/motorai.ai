package ai.motoria.exchangerate.rest;

import ai.motoria.exchangerate.domain.LoadTrigger;
import ai.motoria.exchangerate.dto.ExchangeRateViews;
import ai.motoria.exchangerate.service.ExchangeRateLoader;
import ai.motoria.exchangerate.service.ExchangeRateService;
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
import java.time.LocalDate;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-tipo-cambio-bccr: the public read is open and cacheable; the backoffice is BACKOFFICE or ADMIN only. */
@QuarkusTest
class ExchangeRateResourcesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
    private static final ExchangeRateViews.CurrentRate CURRENT = new ExchangeRateViews.CurrentRate(true, TODAY, TODAY,
            new BigDecimal("507.10"), "SELL", new BigDecimal("500.40"), new BigDecimal("507.10"), "DEMO", false,
            List.of(new ExchangeRateViews.Variation(30, new BigDecimal("503.00"), new BigDecimal("4.10"),
                    new BigDecimal("0.82"))),
            List.of(new ExchangeRateViews.SeriesPoint(TODAY, new BigDecimal("507.10"))));

    @InjectMock
    ExchangeRateService service;

    @InjectMock
    ExchangeRateLoader loader;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
        when(service.publicView()).thenReturn(CURRENT);
        when(service.colonesPerDollarOr(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(service.adminStatus()).thenReturn(new ExchangeRateViews.AdminStatus(false, "BCCR", true, CURRENT, null,
                List.of(), List.of()));
    }

    @Test
    void anyoneReadsTheRateInForceAndItIsCacheable() {
        given().when().get("/exchange-rates/current").then().statusCode(200)
                .header("Cache-Control", equalTo("public, max-age=600"))
                .body("rate", equalTo(507.10f))
                .body("source", equalTo("DEMO"))
                .body("variations[0].days", equalTo(30));
    }

    @Test
    void theBackofficeIsClosedToTheRest() {
        given().when().get("/backoffice/exchange-rates").then().statusCode(401);
        given().when().post("/backoffice/exchange-rates/load").then().statusCode(401);
        verify(loader, never()).load(any(), any(), any());
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aBuyerCannotLoadNorTypeARate() {
        given().when().get("/backoffice/exchange-rates").then().statusCode(403);
        given().when().post("/backoffice/exchange-rates/load").then().statusCode(403);
        given().contentType("application/json").body("{\"date\":\"2026-12-22\",\"buy\":500,\"sell\":507}")
                .when().post("/backoffice/exchange-rates/manual").then().statusCode(403);
        verify(service, never()).registerManual(any());
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void theBackofficeSeesTheStatusLoadsNowAndTypesARate() {
        given().when().get("/backoffice/exchange-rates").then().statusCode(200)
                .body("configured", equalTo(false)).body("provider", equalTo("BCCR"));
        given().when().post("/backoffice/exchange-rates/load").then().statusCode(200);
        verify(loader).load(eq(LoadTrigger.MANUAL), any(), any());

        when(service.registerManual(any())).thenReturn(new ExchangeRateViews.DayRow(TODAY, new BigDecimal("500"),
                new BigDecimal("507"), "MANUAL", null, null, null));
        given().contentType("application/json").body("{\"date\":\"2026-12-22\",\"buy\":500,\"sell\":507}")
                .when().post("/backoffice/exchange-rates/manual").then().statusCode(200)
                .body("source", equalTo("MANUAL"));
        given().contentType("application/json").body("{\"date\":\"2026-12-22\",\"buy\":500}")
                .when().post("/backoffice/exchange-rates/manual").then().statusCode(400);
    }
}
