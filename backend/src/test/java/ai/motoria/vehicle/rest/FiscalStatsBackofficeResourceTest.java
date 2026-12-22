package ai.motoria.vehicle.rest;

import ai.motoria.common.port.MarketPriceSource;
import ai.motoria.vehicle.domain.FiscalStatistics;
import ai.motoria.vehicle.dto.FiscalStatsViews;
import ai.motoria.vehicle.dto.FiscalStatsViews.GroupBy;
import ai.motoria.vehicle.service.FiscalStatsService;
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
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Roles and contract of the fiscal value statistics (add-valor-fiscal-estadisticas): BACKOFFICE and ADMIN only,
 * aggregates only.
 */
@QuarkusTest
class FiscalStatsBackofficeResourceTest {

    private static final String PATH = "/backoffice/fiscal-values/statistics";

    @InjectMock
    FiscalStatsService fiscalStatsService;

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
        FiscalStatistics.Summary few = new FiscalStatistics.Summary(2, 0, false, null, null, null, null, null, null);
        FiscalStatistics.Summary enough = new FiscalStatistics.Summary(6, 1, true, 1.2, 1.25, 20.0, 1.05, 1.4, 0.2);
        when(fiscalStatsService.report(eq("CR"), any(), any(), any())).thenReturn(new FiscalStatsViews.Report("CR",
                MarketPriceSource.CLOSING, GroupBy.BRAND, 5, new BigDecimal("505.00"), 0.1, 10.0, 9, 8, 1, enough,
                List.of(new FiscalStatsViews.Group("TOYOTA", null, null, null, null, null, enough),
                        new FiscalStatsViews.Group("KIA", null, null, null, null, null, few)),
                FiscalStatistics.histogram(List.of(1.0, 1.1, 1.2, 1.3, 1.4, 1.5), 5)));
    }

    @Test
    void anonymousIsRejected() {
        given().when().get(PATH).then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void sellerIsForbidden() {
        given().when().get(PATH).then().statusCode(403);
        verify(fiscalStatsService, never()).report(any(), any(), any(), any());
    }

    @Test
    @TestSecurity(user = "notary-1", roles = "NOTARY")
    void notaryIsForbidden() {
        given().when().get(PATH).then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeReadsTheAggregates() {
        given()
                .queryParam("source", "CLOSING")
                .queryParam("groupBy", "BRAND")
                .when()
                .get(PATH)
                .then()
                .statusCode(200)
                .body("minSamples", equalTo(5))
                .body("excluded", equalTo(1))
                .body("groups[0].brand", equalTo("TOYOTA"))
                .body("groups[0].stats.medianRatio", equalTo(1.2f))
                .body("groups[1].stats.enoughSamples", equalTo(false))
                .body("groups[1].stats.medianRatio", nullValue())
                .body("histogram.size()", equalTo(FiscalStatistics.BUCKETS.size()));
        verify(fiscalStatsService).report(eq("CR"), eq(MarketPriceSource.CLOSING), eq(GroupBy.BRAND), any());
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminReadsTheAggregatesWithTheDefaults() {
        given().when().get(PATH).then().statusCode(200).body("countryCode", equalTo("CR"));
        verify(fiscalStatsService).report(eq("CR"), eq(MarketPriceSource.LISTING), eq(GroupBy.BRAND_MODEL), any());
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void yearsOutOfOrderAreRejected() {
        given()
                .queryParam("yearFrom", 2020)
                .queryParam("yearTo", 2010)
                .when()
                .get(PATH)
                .then()
                .statusCode(400)
                .body("code", equalTo("FISCAL_STATS_INVALID_FILTER"));
    }
}
