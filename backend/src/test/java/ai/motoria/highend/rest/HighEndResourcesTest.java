package ai.motoria.highend.rest;

import ai.motoria.highend.dto.HighEndViews;
import ai.motoria.highend.service.AdvisorService;
import ai.motoria.highend.service.HighEndListingService;
import ai.motoria.highend.service.ReservationService;
import ai.motoria.highend.service.SegmentService;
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
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-gama-alta-coleccion: conditions and labels are public; buying actions need a session; the backoffice is for
 * BACKOFFICE and ADMIN; rules and deposits (they move money) only for ADMIN.
 */
@QuarkusTest
class HighEndResourcesTest {

    @InjectMock
    HighEndListingService listingService;

    @InjectMock
    SegmentService segmentService;

    @InjectMock
    ReservationService reservationService;

    @InjectMock
    AdvisorService advisorService;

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
    }

    @Test
    void theConditionsAndTheLabelsArePublic() {
        when(listingService.terms()).thenReturn(new HighEndViews.Terms(new BigDecimal("500000"),
                new BigDecimal("1000"), 7, 25, 180, null));
        given().when().get("/high-end/terms").then().statusCode(200).body("reservationDays", equalTo(7))
                .body("collectionMinAgeYears", equalTo(25));
        when(listingService.badges(any())).thenReturn(List.of());
        given().when().get("/high-end/badges?ids=" + UUID.randomUUID()).then().statusCode(200);
        given().when().get("/high-end/badges?ids=nope").then().statusCode(400);
    }

    @Test
    void buyingActionsNeedASession() {
        UUID listing = UUID.randomUUID();
        given().when().post("/high-end/listings/" + listing + "/reservation").then().statusCode(401);
        given().contentType("application/json").body("{\"kind\":\"PRICE\"}")
                .when().post("/high-end/listings/" + listing + "/advisor").then().statusCode(401);
        given().when().post("/high-end/listings/" + listing + "/contact").then().statusCode(401);
        verify(reservationService, never()).reserve(any(), any());
    }

    @Test
    @TestSecurity(user = "seller", roles = "SELLER")
    void aSellerCannotUseTheBackoffice() {
        given().when().get("/backoffice/high-end/segments").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void onlyAnAdminChangesTheRulesOrDecidesADeposit() {
        given().contentType("application/json").body("{\"reason\":\"No coincide\"}")
                .when().post("/backoffice/high-end/reservations/" + UUID.randomUUID() + "/refund").then().statusCode(403);
        given().contentType("application/json").body("{}")
                .when().put("/backoffice/high-end/rules").then().statusCode(403);
        verify(reservationService, never()).refund(any(), any(), any());
    }

    @Test
    @TestSecurity(user = "admin", roles = "ADMIN")
    void aDepositDecisionNeedsAReason() {
        given().contentType("application/json").body("{\"reason\":\" \"}")
                .when().post("/backoffice/high-end/reservations/" + UUID.randomUUID() + "/refund").then().statusCode(400);
        verify(reservationService, never()).refund(any(), any(), any());
    }

    @Test
    void parsesAtMostSixtyIds() {
        assertEquals(2, HighEndResource.parseIds(UUID.randomUUID() + "," + UUID.randomUUID()).size());
        StringBuilder many = new StringBuilder();
        for (int index = 0; index < 61; index++) {
            many.append(UUID.randomUUID()).append(',');
        }
        assertThrows(ai.motoria.common.exception.InvalidRequestException.class,
                () -> HighEndResource.parseIds(many.toString()));
    }
}
