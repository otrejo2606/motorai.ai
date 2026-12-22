package ai.motoria.parts.rest;

import ai.motoria.parts.dto.PartsViews;
import ai.motoria.parts.service.BrandService;
import ai.motoria.parts.service.CatalogService;
import ai.motoria.parts.service.CategoryService;
import ai.motoria.parts.service.OfferService;
import ai.motoria.parts.service.OrderService;
import ai.motoria.parts.service.PartsSettlementService;
import ai.motoria.parts.service.StoreService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-marketplace-accesorios: who reaches each side of the marketplace. */
@QuarkusTest
class PartsResourcesTest {

    @InjectMock
    CatalogService catalogService;

    @InjectMock
    CategoryService categoryService;

    @InjectMock
    BrandService brandService;

    @InjectMock
    StoreService storeService;

    @InjectMock
    OfferService offerService;

    @InjectMock
    OrderService orderService;

    @InjectMock
    PartsSettlementService settlementService;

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
    }

    @Test
    void thePublicSearchesACategory() {
        when(catalogService.search(any())).thenReturn(new PartsViews.Search("llantas", "225/55R18", "225/55 R18",
                null, 0, 0, 24, null, List.of(), new PartsViews.Facets(List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), Map.of()), null, null, null));
        given().when().get("/parts/products?category=llantas&size=225/55R18&delivery=INSTALL,PICKUP&attr=bciGroup:24F")
                .then().statusCode(200);
        given().when().get("/parts/products?category=llantas&size=225/57R18").then().statusCode(400);
        given().when().get("/parts/brands").then().statusCode(200);
        given().when().get("/parts/categories").then().statusCode(200);
        verify(categoryService).listPublic();
        verify(categoryService, never()).list(false);
    }

    @Test
    void orderingNeedsASession() {
        given().contentType("application/json").body("{}").when().post("/me/parts/orders").then().statusCode(401);
        verify(orderService, never()).place(any());
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void aBuyerIsNotAStore() {
        given().when().get("/store-portal/offers").then().statusCode(403);
        given().when().get("/backoffice/parts/stores").then().statusCode(403);
        given().contentType("application/json").body("{\"items\":[]}").when().post("/me/parts/orders")
                .then().statusCode(400);
    }

    @Test
    @TestSecurity(user = "store-1", roles = "STORE")
    void theStoreSeesItsPanelButNotTheBackoffice() {
        given().when().get("/store-portal/offers").then().statusCode(200);
        given().contentType("application/json").body("{\"reason\":\"Sin existencia\"}")
                .when().post("/store-portal/orders/" + UUID.randomUUID() + "/reject").then().statusCode(204);
        given().contentType("application/json").body("{}").when()
                .post("/store-portal/orders/" + UUID.randomUUID() + "/confirm").then().statusCode(204);
        given().when().post("/backoffice/parts/settlements?period=2026-12-1").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theBackofficeWorksTheSettlementsAndCategories() {
        given().contentType("application/json").when().post("/backoffice/parts/settlements?period=2026-12-1")
                .then().statusCode(200);
        verify(settlementService).generateNow("2026-12-1");
        // B2: registering the transfer moves money, only ADMIN.
        given().contentType("application/json").body("{\"transferReference\":\"TRF-1\",\"transferDate\":\"2026-12-17\"}")
                .when().post("/backoffice/parts/settlements/" + UUID.randomUUID() + "/paid").then().statusCode(403);
        verify(settlementService, never()).markPaid(any(), any());
        given().when().get("/backoffice/parts/categories").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void theAdminRecordsTheTransferOfASettlement() {
        given().contentType("application/json").body("{\"transferReference\":\"TRF-1\",\"transferDate\":\"2026-12-17\"}")
                .when().post("/backoffice/parts/settlements/" + UUID.randomUUID() + "/paid").then().statusCode(204);
    }

    /** B2: refunds and commissions are money decisions of ADMIN. */
    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theBackofficeNeitherRefundsNorSetsCommissions() {
        UUID id = UUID.randomUUID();
        given().contentType("application/json").body("{\"reason\":\"Reclamo aceptado\"}")
                .when().post("/backoffice/parts/orders/" + id + "/refund").then().statusCode(403);
        given().contentType("application/json").body("{\"commissionPct\":5}")
                .when().put("/backoffice/parts/stores/" + id + "/commission").then().statusCode(403);
        given().contentType("application/json").body("{\"commissionPct\":5}")
                .when().post("/backoffice/parts/stores/" + id + "/approve").then().statusCode(403);
        verify(orderService, never()).adminAction(any(), anyString(), any(), any());
        verify(storeService, never()).changeCommission(any(), any());
        verify(storeService, never()).approve(any(), any());
        given().contentType("application/json").body("{\"commissionPct\":null}")
                .when().post("/backoffice/parts/stores/" + id + "/approve").then().statusCode(204);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void theAdminRefundsAndSetsCommissions() {
        UUID id = UUID.randomUUID();
        given().contentType("application/json").body("{\"reason\":\"Reclamo aceptado\"}")
                .when().post("/backoffice/parts/orders/" + id + "/refund").then().statusCode(204);
        given().contentType("application/json").body("{\"commissionPct\":5}")
                .when().put("/backoffice/parts/stores/" + id + "/commission").then().statusCode(204);
    }
}
