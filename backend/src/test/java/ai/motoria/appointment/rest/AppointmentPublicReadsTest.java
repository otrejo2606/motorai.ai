package ai.motoria.appointment.rest;

import ai.motoria.appointment.domain.Province;
import ai.motoria.appointment.dto.AvailableSlotsResponse;
import ai.motoria.appointment.dto.SafePointResponse;
import ai.motoria.appointment.dto.SlotResponse;
import ai.motoria.appointment.dto.WeeklyWindowDto;
import ai.motoria.appointment.service.AppointmentService;
import ai.motoria.appointment.service.AvailabilityService;
import ai.motoria.appointment.service.SafePointService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-disponibilidad-publica-precio-tarjeta: the safe points and the free slots of a listing are read without a
 * session (the listing page shows the visit block to anyone), while the request of the appointment and the rest of
 * the module still need one.
 */
@QuarkusTest
class AppointmentPublicReadsTest {

    private static final UUID LISTING_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID POINT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant STARTS = Instant.parse("2026-12-30T15:00:00Z");

    @InjectMock
    SafePointService safePointService;

    @InjectMock
    AvailabilityService availabilityService;

    @InjectMock
    AppointmentService appointmentService;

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
        when(safePointService.listActive()).thenReturn(List.of(new SafePointResponse(POINT_ID, "Punto Escazú",
                Province.SAN_JOSE, "Escazú", "Frente al parque",
                List.of(new WeeklyWindowDto(DayOfWeek.MONDAY, "09:00", "17:00")), true,
                Instant.parse("2026-12-01T00:00:00Z"))));
        when(availabilityService.slots(LISTING_ID, POINT_ID)).thenReturn(new AvailableSlotsResponse(LISTING_ID,
                POINT_ID, "America/Costa_Rica", 30,
                List.of(new SlotResponse(STARTS, STARTS.plusSeconds(1800)))));
    }

    @Test
    void anyoneReadsTheActiveSafePoints() {
        given().when().get("/safe-points").then().statusCode(200)
                .body("$", hasSize(1))
                .body("[0].name", equalTo("Punto Escazú"))
                .body("[0].canton", equalTo("Escazú"));
    }

    @Test
    void anyoneReadsTheFreeSlotsOfAListingWithoutTheSeller() {
        given().queryParam("safePointId", POINT_ID.toString())
                .when().get("/appointments/listings/" + LISTING_ID + "/slots").then().statusCode(200)
                .body("listingId", equalTo(LISTING_ID.toString()))
                .body("slots", hasSize(1))
                .body("sellerId", nullValue());
    }

    @Test
    void theRequestOfTheAppointmentStillNeedsASession() {
        String body = new ObjectMapper().createObjectNode()
                .put("listingId", LISTING_ID.toString())
                .put("safePointId", POINT_ID.toString())
                .put("startsAt", "2026-12-30T15:00:00Z")
                .toString();
        given().contentType("application/json").body(body)
                .when().post("/appointments").then().statusCode(401);
        given().when().get("/appointments/mine").then().statusCode(401);
        given().when().get("/appointments/listings/" + LISTING_ID + "/availability").then().statusCode(401);
        verify(appointmentService, never()).request(any());
    }
}
