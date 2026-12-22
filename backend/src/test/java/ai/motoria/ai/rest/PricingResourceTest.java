package ai.motoria.ai.rest;

import ai.motoria.ai.domain.ConfidenceLevel;
import ai.motoria.ai.domain.PriceEstimateStatus;
import ai.motoria.ai.dto.PricingViews;
import ai.motoria.ai.exception.AiErrorCodes;
import ai.motoria.ai.service.ComparablesService;
import ai.motoria.ai.service.ComparisonService;
import ai.motoria.ai.service.FairPriceEstimate;
import ai.motoria.ai.service.FairPriceResult;
import ai.motoria.ai.service.FairPriceService;
import ai.motoria.ai.service.PricingInferenceQueryService;
import ai.motoria.ai.service.RecommendationService;
import ai.motoria.ai.service.ReferencePriceService;
import ai.motoria.ai.service.RunningCostService;
import ai.motoria.common.dto.PageResponse;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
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
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Roles and contracts of the endpoints of add-comparador-precio (design D10): public fair price, comparables and
 * comparison; assistant for signed-in users; manual load for ADMIN; audit for BACKOFFICE and ADMIN.
 */
@QuarkusTest
class PricingResourceTest {

    @InjectMock
    FairPriceService fairPriceService;

    @InjectMock
    ComparablesService comparablesService;

    @InjectMock
    ComparisonService comparisonService;

    @InjectMock
    RecommendationService recommendationService;

    @InjectMock
    ReferencePriceService referencePriceService;

    @InjectMock
    RunningCostService runningCostService;

    @InjectMock
    PricingInferenceQueryService pricingInferenceQueryService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    @BeforeEach
    void setUp() {
        ValueCommands<String, Long> valueCommands = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(valueCommands);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(valueCommands.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    @Test
    void fairPriceShouldBePublicAndAlwaysCarryItsConfidence() {
        UUID listingId = UUID.randomUUID();
        FairPriceEstimate estimate = new FairPriceEstimate(PriceEstimateStatus.INSUFFICIENT_DATA, "CRC",
                new BigDecimal("15000000"), null, null, null, new BigDecimal("0.00"), ConfidenceLevel.LOW, null, null,
                2, 0, 0, new BigDecimal("0.00"), List.of(), List.of(), List.of());
        when(fairPriceService.estimate(listingId)).thenReturn(new FairPriceResult(listingId, UUID.randomUUID(),
                estimate, 5, Instant.parse("2026-12-05T12:00:00Z")));

        given()
                .when()
                .get("/pricing/listings/" + listingId + "/fair-price")
                .then()
                .statusCode(200)
                .body("status", equalTo("INSUFFICIENT_DATA"))
                .body("confidenceLevel", equalTo("LOW"))
                .body("minComparables", equalTo(5))
                // Pública: nunca el nombre de la fuente de los precios de referencia importados.
                .body("$", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasKey("referenceSources")))
                .body("$", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasKey("sourceName")));
    }

    @Test
    void fairPriceOfAnUnpublishedListingShouldBeNotFound() {
        UUID listingId = UUID.randomUUID();
        when(fairPriceService.estimate(listingId)).thenThrow(new NotFoundException(
                AiErrorCodes.PRICING_LISTING_NOT_FOUND, "not published"));

        given()
                .when()
                .get("/pricing/listings/" + listingId + "/fair-price")
                .then()
                .statusCode(404)
                .body("code", equalTo(AiErrorCodes.PRICING_LISTING_NOT_FOUND));
    }

    @Test
    void compareShouldBePublicAndRejectAWrongNumberOfListings() {
        when(comparisonService.compare(anyList())).thenThrow(new InvalidRequestException(
                AiErrorCodes.COMPARE_SIZE_INVALID, "2 to 4"));

        given()
                .when()
                .get("/pricing/compare?id=" + UUID.randomUUID())
                .then()
                .statusCode(400)
                .body("code", equalTo(AiErrorCodes.COMPARE_SIZE_INVALID));
    }

    @Test
    void recommendationsShouldRequireAuthentication() {
        given()
                .contentType("application/json")
                .body("""
                        {"budgetMax": 20000000, "usage": "CITY"}
                        """)
                .when()
                .post("/pricing/recommendations")
                .then()
                .statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void recommendationsShouldValidateTheCriteria() {
        given()
                .contentType("application/json")
                .body("""
                        {"budgetMax": -5, "usage": "CITY"}
                        """)
                .when()
                .post("/pricing/recommendations")
                .then()
                .statusCode(400);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void buyerShouldGetRecommendations() {
        when(recommendationService.recommend(any())).thenReturn(new PricingViews.Recommendation(UUID.randomUUID(),
                "TEMPLATE", "Ordenamos 0 anuncios.", List.of(), 0, "recommendation-rules-v1"));

        given()
                .contentType("application/json")
                .body("""
                        {"budgetMax": 20000000, "usage": "FAMILY", "priorities": ["FAIR_PRICE"], "language": "es"}
                        """)
                .when()
                .post("/pricing/recommendations")
                .then()
                .statusCode(200)
                .body("explanationSource", equalTo("TEMPLATE"));
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void buyerCannotLoadReferencePrices() {
        given()
                .contentType("application/json")
                .body(referencePriceBody())
                .when()
                .post("/admin/pricing/reference-prices")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeCannotLoadReferencePricesButCanAuditInferences() {
        given()
                .contentType("application/json")
                .body(referencePriceBody())
                .when()
                .post("/admin/pricing/reference-prices")
                .then()
                .statusCode(403);

        when(pricingInferenceQueryService.list(eq("PRICE_ESTIMATE"), any(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0L));
        given()
                .when()
                .get("/backoffice/pricing/inferences?useCase=PRICE_ESTIMATE")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void buyerCannotAuditInferences() {
        given()
                .when()
                .get("/backoffice/pricing/inferences")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminShouldLoadAReferencePrice() {
        when(referencePriceService.create(any())).thenReturn(new PricingViews.ReferencePriceView(UUID.randomUUID(),
                "CR", "Toyota", "RAV4", 2020, null, null, null, new BigDecimal("15000000"), "CRC", "Lista agencia",
                null, null, null, null, true, null, "admin-1", null, null, "TOYOTA.RAV4", null));

        given()
                .contentType("application/json")
                .body(referencePriceBody())
                .when()
                .post("/admin/pricing/reference-prices")
                .then()
                .statusCode(201)
                .body("brand", equalTo("Toyota"));
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminShouldImportReferencePrices() {
        when(referencePriceService.importAll(any())).thenReturn(new PricingViews.ImportResult(1, 3, List.of()));

        given()
                .contentType("application/json")
                .body("{\"replaceSource\": \"Lista agencia\", \"rows\": [" + referencePriceBody() + "]}")
                .when()
                .post("/admin/pricing/reference-prices/import")
                .then()
                .statusCode(200)
                .body("created", equalTo(1))
                .body("deactivated", equalTo(3));
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void importWithoutRowsShouldBeRejected() {
        given()
                .contentType("application/json")
                .body("{\"rows\": []}")
                .when()
                .post("/admin/pricing/reference-prices/import")
                .then()
                .statusCode(400);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeCannotImportReferencePrices() {
        given()
                .contentType("application/json")
                .body("{\"rows\": [" + referencePriceBody() + "]}")
                .when()
                .post("/admin/pricing/reference-prices/import")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void referencePriceWithoutSourceShouldBeRejected() {
        given()
                .contentType("application/json")
                .body("""
                        {"brand": "Toyota", "model": "RAV4", "modelYear": 2020, "price": 15000000, "currency": "CRC",
                         "sourceDate": "2026-11-30", "validFrom": "2026-12-01", "validUntil": "2027-03-01"}
                        """)
                .when()
                .post("/admin/pricing/reference-prices")
                .then()
                .statusCode(400);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminShouldListRunningCosts() {
        when(runningCostService.list(any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0L));

        given()
                .when()
                .get("/admin/pricing/running-costs")
                .then()
                .statusCode(200);
    }

    private static String referencePriceBody() {
        return """
                {"brand": "Toyota", "model": "RAV4", "modelYear": 2020, "price": 15000000, "currency": "CRC",
                 "sourceName": "Lista agencia", "sourceDate": "2026-11-30", "validFrom": "2026-12-01",
                 "validUntil": "2027-03-01"}
                """;
    }
}
