package ai.motoria.garage.rest;

import ai.motoria.garage.dto.GarageRequests;
import ai.motoria.garage.dto.GarageViews;
import ai.motoria.garage.service.GarageBackofficeService;
import ai.motoria.garage.service.GarageService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-mi-garaje: the garage needs a session; the backoffice view and the policy check need staff roles. */
@QuarkusTest
class GarageResourcesTest {

    private static final UUID USER = UUID.fromString("11111111-1111-4111-8111-000000000002");

    @InjectMock
    GarageService service;

    @InjectMock
    GarageBackofficeService backoffice;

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
        when(jwt.getSubject()).thenReturn(USER.toString());
    }

    @Test
    void withoutSessionTheGarageIsClosed() {
        given().when().get("/me/garage").then().statusCode(401);
        verify(service, never()).mine(any());
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aBuyerRegistersACar() {
        when(service.create(any(), any(GarageRequests.SaveCar.class))).thenReturn(new GarageViews.Car(UUID.randomUUID(),
                "BCD123", null, null, "Toyota", "Corolla", 2019, null, null, null, List.of(), Instant.now()));
        given().contentType("application/json")
                .body("{\"plate\":\"BCD123\",\"brand\":\"Toyota\",\"model\":\"Corolla\",\"modelYear\":2019}")
                .when().post("/me/garage/cars").then().statusCode(201).body("plate", equalTo("BCD123"));
        given().contentType("application/json").body("{\"plate\":\"\"}")
                .when().post("/me/garage/cars").then().statusCode(400);
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aBuyerCannotSeeTheBackofficeOrVerifyAPolicy() {
        given().when().get("/backoffice/garage/summary").then().statusCode(403);
        given().contentType("application/json")
                .body("{\"policyNumber\":\"P-1\",\"startsOn\":\"2026-01-01\",\"expiresOn\":\"2027-01-01\","
                        + "\"documentReviewed\":true}")
                .when().post("/backoffice/garage/cars/" + UUID.randomUUID() + "/insurance/verify")
                .then().statusCode(403);
        verify(backoffice, never()).summary();
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void theBackofficeSeesTheCounts() {
        when(backoffice.summary()).thenReturn(new GarageViews.Summary(3, 2, 2, 0, 1, 1, 0, 1));
        given().when().get("/backoffice/garage/summary").then().statusCode(200)
                .body("cars", equalTo(3)).body("brokerContacts", equalTo(1));
    }
}
