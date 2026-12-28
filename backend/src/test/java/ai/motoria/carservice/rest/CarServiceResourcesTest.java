package ai.motoria.carservice.rest;

import ai.motoria.carservice.dto.ServiceViews;
import ai.motoria.carservice.exception.CarServiceErrorCodes;
import ai.motoria.carservice.service.BookingService;
import ai.motoria.carservice.service.CatalogQueryService;
import ai.motoria.carservice.service.PartnerServicesService;
import ai.motoria.carservice.service.PurchaseService;
import ai.motoria.carservice.service.QuoteService;
import ai.motoria.carservice.service.ServiceAdminService;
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

import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.lessThan;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-servicios-carro: who reaches each side of «Servicios para su carro». */
@QuarkusTest
class CarServiceResourcesTest {

    private static final String QUOTE = """
            {"category": "BODY_PAINT", "description": "Golpe en la puerta trasera derecha", "photos": [],
             "placeCode": "101"}
            """;

    @InjectMock
    CatalogQueryService catalog;

    @InjectMock
    BookingService bookingService;

    @InjectMock
    PurchaseService purchaseService;

    @InjectMock
    QuoteService quoteService;

    @InjectMock
    PartnerServicesService partnerServices;

    @InjectMock
    ServiceAdminService adminService;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    private ValueCommands<String, Long> counters;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        counters = mock(ValueCommands.class);
        KeyCommands<String> keyCommands = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(counters);
        when(redisDataSource.key()).thenReturn(keyCommands);
        when(counters.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(null);
    }

    @Test
    void anyoneSeesTheServicesButNotTheCustomerSide() {
        given().when().get("/services?category=DETAILING&size=SUV").then().statusCode(lessThan(300));
        given().when().get("/services/info").then().statusCode(lessThan(300));
        given().when().get("/services?category=NOPE").then().statusCode(404);
        given().when().get("/me/services/bookings").then().statusCode(401);
        given().contentType("application/json").body(QUOTE).when().post("/me/services/quotes").then().statusCode(401);
        given().when().get("/partner-portal/services/quotes").then().statusCode(401);
        given().when().get("/backoffice/services/settings").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "11111111-1111-4111-8111-000000000002", roles = "BUYER")
    void aCustomerUsesTheirSideOnly() {
        // Audit finding 20: the list is paged; the body is still the array and the total travels in a header.
        when(bookingService.mine(0, 100)).thenReturn(new ai.motoria.common.dto.PageResponse<>(
                java.util.List.of(), 0, 100, 0));
        when(bookingService.mine(2, 25)).thenReturn(new ai.motoria.common.dto.PageResponse<>(
                java.util.List.of(), 2, 25, 230));
        when(quoteService.mine(0, 50)).thenReturn(new ai.motoria.common.dto.PageResponse<>(
                java.util.List.of(), 0, 50, 7));
        given().when().get("/me/services/bookings").then().statusCode(200)
                .header("X-Total-Count", "0").body("size()", org.hamcrest.Matchers.is(0));
        given().when().get("/me/services/bookings?page=2&size=25").then().statusCode(200)
                .header("X-Total-Count", "230");
        given().when().get("/me/services/quotes").then().statusCode(200).header("X-Total-Count", "7");
        given().when().get("/partner-portal/services/catalog").then().statusCode(403);
        given().when().get("/backoffice/services/bookings").then().statusCode(403);
        given().contentType("application/json").body("{}").when().put("/backoffice/services/settings")
                .then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "11111111-1111-4111-8111-000000000002", roles = "BUYER")
    void anotherPersonsBookingOrRequestIsNotFound() {
        UUID id = UUID.randomUUID();
        when(bookingService.mineOne(id)).thenThrow(new NotFoundException(
                CarServiceErrorCodes.SERVICES_BOOKING_NOT_FOUND, "Booking not found"));
        when(quoteService.mineOne(id)).thenThrow(new NotFoundException(CarServiceErrorCodes.SERVICES_QUOTE_NOT_FOUND,
                "Quote request not found"));
        given().when().get("/me/services/bookings/" + id).then().statusCode(404)
                .body("code", equalTo(CarServiceErrorCodes.SERVICES_BOOKING_NOT_FOUND));
        given().when().get("/me/services/quotes/" + id).then().statusCode(404)
                .body("code", equalTo(CarServiceErrorCodes.SERVICES_QUOTE_NOT_FOUND));
    }

    @Test
    @TestSecurity(user = "11111111-1111-4111-8111-000000000002", roles = "BUYER")
    void quoteRequestsHaveADailyQuota() {
        when(counters.incr(anyString())).thenReturn(6L);
        given().contentType("application/json").body(QUOTE).when().post("/me/services/quotes").then()
                .statusCode(429).body("code", equalTo("DAILY_QUOTA_EXCEEDED"));
        verify(quoteService, never()).create(any());
    }

    @Test
    @TestSecurity(user = "11111111-1111-4111-8111-000000000002", roles = "BUYER")
    void aQuoteRequestIsValidated() {
        given().contentType("application/json").body("""
                {"category": "BODY_PAINT", "description": "corto", "placeCode": "101"}
                """).when().post("/me/services/quotes").then().statusCode(400);
        given().contentType("application/json").body("""
                {"category": "BODY_PAINT", "description": "Golpe en la puerta", "placeCode": "../x"}
                """).when().post("/me/services/quotes").then().statusCode(400);
        verify(quoteService, never()).create(any());
    }

    @Test
    @TestSecurity(user = "11111111-1111-4111-8111-000000000007", roles = "PARTNER")
    void aPartnerUsesItsPanel() {
        when(quoteService.inbox(any())).thenReturn(List.of());
        given().when().get("/partner-portal/services/quotes").then().statusCode(200);
        given().when().get("/partner-portal/services/bookings").then().statusCode(lessThan(300));
        given().when().get("/backoffice/services/quotes").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theBackofficeReadsButOnlyAnAdminChangesTheParameters() {
        given().when().get("/backoffice/services/bookings").then().statusCode(lessThan(300));
        given().when().get("/backoffice/services/settings").then().statusCode(lessThan(300));
        given().contentType("application/json").body(settings()).when().put("/backoffice/services/settings")
                .then().statusCode(403);
        verify(adminService, never()).updateSettings(any());
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void anAdminChangesTheCommissions() {
        when(adminService.updateSettings(any())).thenReturn(new ServiceViews.Settings(java.util.Map.of(),
                java.math.BigDecimal.TEN, 24, 40, 5, java.math.BigDecimal.TEN, null, null));
        given().contentType("application/json").body(settings()).when().put("/backoffice/services/settings")
                .then().statusCode(200);
    }

    private static String settings() {
        return """
                {"commissionPct": {"WRAP": 8}, "defaultCommissionPct": 12, "quoteResponseHours": 24,
                 "quoteRadiusKm": 40, "quoteMaxPartners": 5, "sellerDiscountPct": 10}
                """;
    }
}
