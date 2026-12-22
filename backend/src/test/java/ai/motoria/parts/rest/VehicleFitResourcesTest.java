package ai.motoria.parts.rest;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.parts.dto.FitViews;
import ai.motoria.parts.exception.PartsErrorCodes;
import ai.motoria.parts.service.FitAdminService;
import ai.motoria.parts.service.VehicleFitService;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** add-accesorios-compatibles: who reaches «Accesorios para su carro» and its backoffice. */
@QuarkusTest
class VehicleFitResourcesTest {

    private static final FitViews.ForVehicle EMPTY = new FitViews.ForVehicle(null, 0, List.of(), List.of());

    @InjectMock
    VehicleFitService fitService;

    @InjectMock
    FitAdminService adminService;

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
        when(fitService.forManual(any(), any())).thenReturn(EMPTY);
        when(fitService.forListing(any(), any())).thenReturn(EMPTY);
    }

    @Test
    void thePublicAsksByListingOrByMakeAndModel() {
        given().when().get("/parts/for-vehicle?make=MITSUBISHI&model=MITSUBISHI.MONTERO-SPORT&year=2014"
                + "&drivetrain=FOUR_WD&section=aros&page=0&size=4").then().statusCode(200);
        given().when().get("/parts/for-vehicle?listingId=" + UUID.randomUUID()).then().statusCode(200);
        given().when().get("/parts/for-vehicle").then().statusCode(400)
                .body("code", equalTo(PartsErrorCodes.PARTS_VEHICLE_INVALID));
    }

    @Test
    void aListingThatIsNotPublishedIsNotFound() {
        UUID draft = UUID.randomUUID();
        when(fitService.forListing(eq(draft), any())).thenThrow(new NotFoundException(
                PartsErrorCodes.PARTS_VEHICLE_NOT_FOUND, "Vehicle not found"));
        given().when().get("/parts/for-vehicle?listingId=" + draft).then().statusCode(404);
    }

    @Test
    void aGarageCarNeedsASession() {
        given().when().get("/me/parts/for-vehicle/" + UUID.randomUUID()).then().statusCode(401);
        verify(fitService, never()).forGarageCar(any(), any(), any(), any());
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void anotherPersonsCarIsNotFound() {
        UUID foreign = UUID.randomUUID();
        when(fitService.forGarageCar(eq(foreign), isNull(), isNull(), any())).thenThrow(new NotFoundException(
                PartsErrorCodes.PARTS_VEHICLE_NOT_FOUND, "Vehicle not found"));
        given().when().get("/me/parts/for-vehicle/" + foreign).then().statusCode(404);
        UUID own = UUID.randomUUID();
        when(fitService.forGarageCar(eq(own), any(), any(), any())).thenReturn(EMPTY);
        given().when().get("/me/parts/for-vehicle/" + own + "?drivetrain=FOUR_WD").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void aBuyerDoesNotManageKits() {
        given().when().get("/backoffice/parts-fit/kits").then().statusCode(403);
        given().when().get("/backoffice/parts-fit/wheel-specs").then().statusCode(403);
        verifyNoInteractions(adminService);
    }

    @Test
    @TestSecurity(user = "store-1", roles = "STORE")
    void aStoreDoesNotManageKits() {
        given().contentType("application/json").body("{}").when().post("/backoffice/parts-fit/kits")
                .then().statusCode(403);
        verifyNoInteractions(adminService);
    }

    @Test
    void aPurchaseOfSeveralStoresNeedsASession() {
        given().contentType("application/json").body("{\"orders\":[]}").when().post("/me/parts/orders/purchase")
                .then().statusCode(401);
    }

    @Test
    void theBackofficeOfKitsNeedsASession() {
        given().when().get("/backoffice/parts-fit/kits").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theBackofficeManagesKitsAndWheelData() {
        given().when().get("/backoffice/parts-fit/kits").then().statusCode(200);
        given().when().get("/backoffice/parts-fit/wheel-specs").then().statusCode(200);
        given().contentType("application/json").body("{\"name\":\"Kit\",\"items\":[]}").when()
                .post("/backoffice/parts-fit/kits").then().statusCode(400);
        given().contentType("application/json").body("{\"make\":\"MITSUBISHI\",\"model\":\"MITSUBISHI.MONTERO-SPORT\","
                        + "\"yearFrom\":2009,\"yearTo\":2015,\"boltPattern\":\"6x139.7\"}").when()
                .post("/backoffice/parts-fit/wheel-specs").then().statusCode(204); // the mock answers nothing
        given().when().delete("/backoffice/parts-fit/kits/" + UUID.randomUUID()).then().statusCode(204);
        verify(adminService).kits();
        verify(adminService).createWheelSpec(any());
    }
}
