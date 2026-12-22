package ai.motoria.vehiclereport.rest;

import ai.motoria.common.exception.NotFoundException;
import ai.motoria.vehiclereport.domain.SectionStatus;
import ai.motoria.vehiclereport.dto.VehicleReportViews;
import ai.motoria.vehiclereport.exception.VehicleReportErrorCodes;
import ai.motoria.vehiclereport.service.VehicleReportService;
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
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * add-informe-vehiculo: the report of a published listing is public; the ones of a verification order and of a garage
 * car need a session; the one by vehicle is of the backoffice. What is not the reader's answers 404, never 403.
 */
@QuarkusTest
class VehicleReportResourceTest {

    private static final UUID USER = UUID.fromString("11111111-1111-4111-8111-000000000002");
    private static final UUID ID = UUID.fromString("22222222-2222-4222-8222-000000000009");

    @InjectMock
    VehicleReportService service;

    @InjectMock
    RedisDataSource redisDataSource;

    @InjectMock
    JsonWebToken jwt;

    private ValueCommands<String, Long> values;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        values = mock(ValueCommands.class);
        KeyCommands<String> keys = mock(KeyCommands.class);
        when(redisDataSource.value(Long.class)).thenReturn(values);
        when(redisDataSource.key()).thenReturn(keys);
        when(values.incr(anyString())).thenReturn(1L);
        when(jwt.getSubject()).thenReturn(USER.toString());
    }

    private static VehicleReportViews.Report report(String context) {
        VehicleReportViews.Meta notChecked = VehicleReportViews.Meta.notChecked("COSEVI", "NO_PUBLIC_SERVICE");
        return new VehicleReportViews.Report(context, "PUBLIC", Instant.parse("2026-12-01T00:00:00Z"),
                new VehicleReportViews.VehicleHeader("Hyundai", "Tucson", 2019, "CAR", null, 7, "KMH**************",
                        null),
                ID, "MOT-1", null, null, null, null,
                new VehicleReportViews.RoadSection(notChecked, notChecked, null, null, null, null), null, null, null);
    }

    @Test
    void aVisitorReadsTheReportOfAPublishedListing() {
        when(service.forListing(ID)).thenReturn(report("LISTING"));
        given().when().get("/vehicle-reports/listings/" + ID).then().statusCode(200)
                .header("Cache-Control", containsString("no-store"))
                .body("context", equalTo("LISTING"))
                .body("vehicle.plate", nullValue())
                .body("vehicle.plateLastDigit", equalTo(7))
                .body("road.fines.status", equalTo(SectionStatus.NO_CONSULTADO.name()))
                .body("road.fines.source", equalTo("COSEVI"));
    }

    @Test
    void aListingThatIsNotVisibleAnswers404() {
        when(service.forListing(ID)).thenThrow(new NotFoundException(VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND,
                "Vehicle report not found"));
        when(service.healthyMileageForListing(ID)).thenThrow(new NotFoundException(
                VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND, "Vehicle report not found"));
        given().when().get("/vehicle-reports/listings/" + ID).then().statusCode(404)
                .body("code", equalTo(VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND));
        given().when().get("/vehicle-reports/listings/" + ID + "/healthy-mileage").then().statusCode(404);
        given().when().get("/vehicle-reports/listings/not-a-uuid").then().statusCode(404);
    }

    @Test
    void theHealthyMileageOfAListingIsPublic() {
        when(service.healthyMileageForListing(ID)).thenReturn(new VehicleReportViews.HealthyMileageView(
                VehicleReportViews.Meta.available("MOTORIA", null), "EXPECTED", 96000, "LISTING_DECLARED", 2019, 7.5,
                12800L, 56250L, 112500L, 168750L, "CONFIGURED_AVERAGE", 0, 30, "CAR", null, null, null, null, null,
                List.of()));
        given().when().get("/vehicle-reports/listings/" + ID + "/healthy-mileage").then().statusCode(200)
                .body("classification", equalTo("EXPECTED"))
                .body("basis", equalTo("CONFIGURED_AVERAGE"));
    }

    @Test
    void theQuotaStopsAReaderThatAsksTooMuch() {
        when(values.incr(anyString())).thenReturn(100000L);
        given().when().get("/vehicle-reports/listings/" + ID).then().statusCode(429);
        verify(service, never()).forListing(any());
    }

    @Test
    void theReportsOfAnOrderAndOfAGarageCarNeedASession() {
        given().when().get("/vehicle-reports/verification-orders/" + ID).then().statusCode(401);
        given().when().get("/vehicle-reports/garage-cars/" + ID).then().statusCode(401);
        given().when().get("/backoffice/vehicle-reports/vehicles/" + ID).then().statusCode(401);
        verify(service, never()).forVerification(any());
        verify(service, never()).forGarageCar(any());
        verify(service, never()).forVehicle(any());
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void anotherPersonsOrderOrCarIsNotFoundAndTheBackofficeViewIsForbidden() {
        when(service.forVerification(ID)).thenThrow(new NotFoundException(
                VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND, "Vehicle report not found"));
        when(service.forGarageCar(ID)).thenThrow(new NotFoundException(
                VehicleReportErrorCodes.VEHICLE_REPORT_NOT_FOUND, "Vehicle report not found"));
        given().when().get("/vehicle-reports/verification-orders/" + ID).then().statusCode(404);
        given().when().get("/vehicle-reports/garage-cars/" + ID).then().statusCode(404);
        given().when().get("/backoffice/vehicle-reports/vehicles/" + ID).then().statusCode(403);
        verify(service, never()).forVehicle(any());
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void theOwnerReadsTheirReports() {
        when(service.forVerification(ID)).thenReturn(report("VERIFICATION"));
        when(service.forGarageCar(ID)).thenReturn(report("GARAGE"));
        given().when().get("/vehicle-reports/verification-orders/" + ID).then().statusCode(200)
                .header("Cache-Control", containsString("no-store")).body("context", equalTo("VERIFICATION"));
        given().when().get("/vehicle-reports/garage-cars/" + ID).then().statusCode(200)
                .body("context", equalTo("GARAGE"));
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void theBackofficeReadsTheReportOfAVehicle() {
        when(service.forVehicle(ID)).thenReturn(report("BACKOFFICE"));
        given().when().get("/backoffice/vehicle-reports/vehicles/" + ID).then().statusCode(200)
                .body("context", equalTo("BACKOFFICE"));
    }
}
