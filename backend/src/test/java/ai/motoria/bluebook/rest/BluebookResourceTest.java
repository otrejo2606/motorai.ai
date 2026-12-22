package ai.motoria.bluebook.rest;

import ai.motoria.bluebook.dto.BluebookViews;
import ai.motoria.bluebook.exception.BluebookErrorCodes;
import ai.motoria.bluebook.service.BluebookCoverageService;
import ai.motoria.bluebook.service.BluebookService;
import ai.motoria.common.exception.InvalidRequestException;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-bluebook: the guide is public, aggregated and limited by the daily quota; the coverage is of the backoffice and
 * the manual snapshot of the ADMIN.
 */
@QuarkusTest
class BluebookResourceTest {

    @InjectMock
    BluebookService service;

    @InjectMock
    BluebookCoverageService coverageService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    org.eclipse.microprofile.jwt.JsonWebToken jwt;

    private ValueCommands<String, Long> values;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        values = mock(ValueCommands.class);
        KeyCommands<String> keys = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(values);
        when(redisDataSource.key()).thenReturn(keys);
        when(values.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn("11111111-1111-4111-8111-000000000002");
    }

    private static BluebookViews.Guide guide(String status, BluebookViews.Figures figures) {
        return new BluebookViews.Guide(status, "HYUNDAI", "HYUNDAI.TUCSON", "Hyundai", "Tucson", 2019, "CAR", "CRC",
                LocalDate.of(2026, 12, 22), figures == null ? 3 : 9, 5, figures == null ? null : "LOW",
                figures == null ? "REFERENCE_PRICES" : "MOTORIA_LISTINGS", figures, null, null, null,
                figures == null ? new BluebookViews.ReferenceSummary(LocalDate.of(2026, 11, 1), 3,
                        new BigDecimal("11400000"), new BigDecimal("10900000"), new BigDecimal("12000000")) : null,
                List.of(new BluebookViews.YearCount(2019, figures == null ? 3 : 9, figures != null)),
                new BluebookViews.Points(status, "CRC", "Hyundai", "Tucson", 2016, 2022, 0, 5, 0, null, null,
                        List.of()));
    }

    @Test
    void thePublicGuideNeverNamesTheSourceOfTheReferencePrices() {
        when(service.guide("hyundai", "tucson", 2019)).thenReturn(guide("REFERENCE_ONLY", null));

        String body = given().when().get("/bluebook?make=hyundai&model=tucson&year=2019").then().statusCode(200)
                .body("status", equalTo("REFERENCE_ONLY"))
                .body("source", equalTo("REFERENCE_PRICES"))
                .body("reference.prices", equalTo(3))
                .body("reference.average", equalTo(11400000))
                .body("reference.asOf", equalTo("2026-11-01"))
                .body("reference", not(org.hamcrest.Matchers.hasKey("sourceName")))
                .body("$", not(org.hamcrest.Matchers.hasKey("references")))
                .extract().asString();
        org.junit.jupiter.api.Assertions.assertFalse(body.contains("sourceName"), body);
    }

    @Test
    void anyoneReadsTheGuideWithoutASession() {
        when(service.guide("hyundai", "tucson", 2019)).thenReturn(guide("OK", new BluebookViews.Figures(
                new BigDecimal("11300000"), new BigDecimal("11400000"), new BigDecimal("10500000"),
                new BigDecimal("12000000"), 9, 0, 1, new BigDecimal("505.5"))));

        given().when().get("/bluebook?make=hyundai&model=tucson&year=2019").then().statusCode(200)
                .header("Cache-Control", containsString("max-age=300"))
                .body("status", equalTo("OK"))
                .body("figures.median", equalTo(11400000))
                .body("figures.low", equalTo(10500000))
                .body("figures.high", equalTo(12000000))
                .body("figures.listings", equalTo(9))
                .body("source", equalTo("MOTORIA_LISTINGS"))
                .body("asOf", equalTo("2026-12-22"))
                .body("$", not(org.hamcrest.Matchers.hasKey("id")));
        verify(values).incr(contains("quota:bluebook:"));
    }

    @Test
    void belowTheSampleTheAnswerSaysInsufficientDataWithoutFigures() {
        when(service.guide("hyundai", "tucson", null)).thenReturn(guide("INSUFFICIENT_DATA", null));

        given().when().get("/bluebook?make=hyundai&model=tucson").then().statusCode(200)
                .body("status", equalTo("INSUFFICIENT_DATA"))
                .body("figures", nullValue())
                .body("listings", equalTo(3))
                .body("minSample", equalTo(5));
        given().when().get("/bluebook/years?make=hyundai&model=tucson").then().statusCode(200)
                .body("[0].year", equalTo(2019))
                .body("[0].enough", equalTo(false));
    }

    @Test
    void aMalformedQueryAnswers400() {
        when(service.guide(null, null, null)).thenThrow(new InvalidRequestException(
                BluebookErrorCodes.BLUEBOOK_QUERY_INVALID, "The make and the model are required"));
        given().when().get("/bluebook").then().statusCode(400).body("code", equalTo("BLUEBOOK_QUERY_INVALID"));
        given().when().get("/bluebook?make=a&model=b&year=abc").then().statusCode(404);
    }

    @Test
    void theDailyQuotaStopsHarvesting() {
        when(values.incr(contains("quota:bluebook:"))).thenReturn(601L);
        given().when().get("/bluebook?make=hyundai&model=tucson").then().statusCode(429)
                .body("code", equalTo("DAILY_QUOTA_EXCEEDED"));
        given().when().get("/bluebook/models").then().statusCode(429);
        verify(service, never()).guide(anyString(), anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void theListOfModelsIsPublic() {
        when(service.models(24)).thenReturn(List.of(new BluebookViews.ModelEntry("HYUNDAI", "HYUNDAI.TUCSON",
                "Hyundai", "Tucson", "CAR", "MEDIUM", List.of(2020, 2019))));
        given().when().get("/bluebook/models").then().statusCode(200)
                .body("[0].model", equalTo("HYUNDAI.TUCSON"))
                .body("[0].years[0]", equalTo(2020));
    }

    @Test
    void theBackofficeIsClosedToVisitors() {
        given().when().get("/backoffice/bluebook/coverage").then().statusCode(401);
        given().when().post("/backoffice/bluebook/snapshots").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void theBackofficeIsClosedToOtherRoles() {
        given().when().get("/backoffice/bluebook/coverage").then().statusCode(403);
        given().when().post("/backoffice/bluebook/snapshots").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void theBackofficeReadsTheCoverageButOnlyAnAdminRunsTheSnapshot() {
        when(coverageService.coverage("tucson", "ENOUGH")).thenReturn(new BluebookViews.Coverage(
                LocalDate.of(2026, 12, 22), null, 5, 2, 1, 3, 2, false, List.of()));
        given().when().get("/backoffice/bluebook/coverage?q=tucson&sample=ENOUGH").then().statusCode(200)
                .body("modelsWithSample", equalTo(1))
                .body("minSample", equalTo(5));
        given().when().post("/backoffice/bluebook/snapshots").then().statusCode(403);
        verify(coverageService, never()).snapshotNow();
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void anAdminTakesTodaysSnapshotAgain() {
        when(coverageService.snapshotNow()).thenReturn(new BluebookViews.SnapshotOutcome(true,
                LocalDate.of(2026, 12, 22), 12, 40, 3, 2));
        given().when().post("/backoffice/bluebook/snapshots").then().statusCode(200)
                .body("taken", equalTo(true))
                .body("groups", equalTo(12));
    }
}
