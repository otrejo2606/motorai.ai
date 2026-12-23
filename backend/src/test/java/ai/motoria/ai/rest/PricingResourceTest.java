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
import ai.motoria.ai.service.MaintenancePlanService;
import ai.motoria.ai.service.OwnershipCostService;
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
    OwnershipCostService ownershipCostService;

    @InjectMock
    MaintenancePlanService maintenancePlanService;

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

    @Test
    void runningCostsOfAListingShouldBePublicWithItsSourceAndAssumptions() {
        UUID listingId = UUID.randomUUID();
        when(ownershipCostService.forListing(listingId)).thenReturn(new PricingViews.OwnershipCost(listingId,
                "GASOLINE",
                new PricingViews.Consumption("EPA", "NO_TRANSMISSION", true, 2019, 2, new BigDecimal("11.1"),
                        new BigDecimal("14.6"), new BigDecimal("12.5"), new BigDecimal("9.0"), new BigDecimal("6.8"),
                        new BigDecimal("8.0"), null, null, null),
                new PricingViews.FuelCostEstimate("GASOLINE", new BigDecimal("700"), "LITER", "CRC",
                        java.time.LocalDate.of(2026, 1, 1), "Ejemplo", 15000, new BigDecimal("70000"),
                        new BigDecimal("840000")),
                new PricingViews.Maintenance("SUV", 3, List.of(new PricingViews.MaintenanceServicePrice("OIL_CHANGE",
                        new BigDecimal("34000"), new BigDecimal("42000"), new BigDecimal("46000"), 3, "CRC")), 1,
                        List.of(), null)));

        given()
                .when()
                .get("/pricing/listings/" + listingId + "/running-costs")
                .then()
                .statusCode(200)
                .body("consumption.source", equalTo("EPA"))
                .body("consumption.matchLevel", equalTo("NO_TRANSMISSION"))
                .body("consumption.approximate", equalTo(true))
                .body("consumption.combinedKml", equalTo(12.5f))
                .body("consumption.combinedL100", equalTo(8.0f))
                .body("fuelCost.monthly", equalTo(70000))
                .body("fuelCost.annualKm", equalTo(15000))
                .body("fuelCost.priceDate", equalTo("2026-01-01"))
                .body("maintenance.services[0].kind", equalTo("OIL_CHANGE"))
                .body("maintenance.services[0].workshops", equalTo(3))
                .body("maintenance.withheld", equalTo(1));
    }

    @Test
    void maintenancePlansAndTheCostConfigShouldBeOnlyForTheAdmin() {
        given().when().get("/admin/pricing/maintenance-plans").then().statusCode(401);
        given().when().get("/admin/pricing/running-costs/config").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminShouldLoadAMaintenancePlanLineAndReadTheCostConfig() {
        when(maintenancePlanService.list(any(), anyBoolean(), anyInt(), anyInt()))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0L));
        when(maintenancePlanService.config()).thenReturn(new PricingViews.OwnershipCostConfig(15000, "CRC", null,
                null, null, null, null));

        given().when().get("/admin/pricing/maintenance-plans").then().statusCode(200);
        given().when().get("/admin/pricing/running-costs/config").then().statusCode(200)
                .body("annualKm", equalTo(15000))
                .body("gasolinePrice", org.hamcrest.Matchers.nullValue());
        given()
                .contentType("application/json")
                .body("""
                        {"vehicleSize": "SUV", "serviceKind": "OIL_CHANGE", "intervalKm": 10000, "costMin": 30000,
                         "costMax": 45000, "currency": "CRC", "sourceName": "Manual del propietario",
                         "sourceDate": "2026-11-30"}
                        """)
                .when()
                .post("/admin/pricing/maintenance-plans")
                .then()
                .statusCode(201);
        // A kind outside the list never reaches the service.
        given()
                .contentType("application/json")
                .body("""
                        {"vehicleSize": "SUV", "serviceKind": "PAINT", "intervalKm": 10000, "costMin": 30000,
                         "costMax": 45000, "currency": "CRC", "sourceName": "x", "sourceDate": "2026-11-30"}
                        """)
                .when()
                .post("/admin/pricing/maintenance-plans")
                .then()
                .statusCode(400);
    }

    private static String referencePriceBody() {
        return """
                {"brand": "Toyota", "model": "RAV4", "modelYear": 2020, "price": 15000000, "currency": "CRC",
                 "sourceName": "Lista agencia", "sourceDate": "2026-11-30", "validFrom": "2026-12-01",
                 "validUntil": "2027-03-01"}
                """;
    }
}
