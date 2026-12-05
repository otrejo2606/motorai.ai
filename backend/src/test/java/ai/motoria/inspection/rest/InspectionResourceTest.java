package ai.motoria.inspection.rest;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.inspection.service.InspectionCaptureService;
import ai.motoria.inspection.service.InspectionReportService;
import ai.motoria.inspection.service.InspectionRequestService;
import ai.motoria.inspection.service.InspectionReviewService;
import ai.motoria.partner.service.PartnerAdminService;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Roles on the inspection, backoffice and partner administration endpoints (F2 design D9). Ownership is decided in
 * the services; here they are simulated.
 */
@QuarkusTest
class InspectionResourceTest {

    @InjectMock
    InspectionRequestService inspectionRequestService;

    @InjectMock
    InspectionCaptureService inspectionCaptureService;

    @InjectMock
    InspectionReviewService inspectionReviewService;

    @InjectMock
    InspectionReportService inspectionReportService;

    @InjectMock
    PartnerAdminService partnerAdminService;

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
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void buyerCannotRequestACertification() {
        given()
                .contentType("application/json")
                .body("""
                        {"listingId": "%s", "mode": "REMOTE"}
                        """.formatted(UUID.randomUUID()))
                .when()
                .post("/inspections")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void missingOdometerPhotoShouldReturnTheMissingSlots() {
        when(inspectionRequestService.create(any())).thenThrow(new BusinessRuleException(
                "INSPECTION_PHOTOS_INCOMPLETE", "missing", List.of("DASHBOARD_ODOMETER")));

        given()
                .contentType("application/json")
                .body("""
                        {"listingId": "%s", "mode": "REMOTE"}
                        """.formatted(UUID.randomUUID()))
                .when()
                .post("/inspections")
                .then()
                .statusCode(422)
                .body("code", equalTo("INSPECTION_PHOTOS_INCOMPLETE"))
                .body("details[0]", equalTo("DASHBOARD_ODOMETER"));
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void sellerCannotCaptureAtAPartner() {
        given()
                .contentType("application/json")
                .when()
                .post("/inspections/%s/check-in".formatted(UUID.randomUUID()))
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void sellerCannotOpenTheBackofficeTray() {
        given()
                .when()
                .get("/backoffice/inspections")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void levelAboveTheMaximumShouldReturnStableCode() {
        UUID inspectionId = UUID.randomUUID();
        when(inspectionReviewService.approve(eq(inspectionId), any())).thenThrow(new BusinessRuleException(
                "INSPECTION_LEVEL_ABOVE_MAXIMUM", "above"));

        given()
                .contentType("application/json")
                .body("""
                        {"level": "MOTORIA_CERTIFIED"}
                        """)
                .when()
                .post("/backoffice/inspections/%s/approve".formatted(inspectionId))
                .then()
                .statusCode(422)
                .body("code", equalTo("INSPECTION_LEVEL_ABOVE_MAXIMUM"));
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeCannotApprovePartners() {
        given()
                .contentType("application/json")
                .body("""
                        {"documentsVerified": true, "protocolTrained": true}
                        """)
                .when()
                .post("/admin/partners/%s/approve".formatted(UUID.randomUUID()))
                .then()
                .statusCode(403);
    }

    @Test
    void anonymousReportWithoutCertificateShouldBeNotFound() {
        UUID inspectionId = UUID.randomUUID();
        when(inspectionReportService.report(inspectionId)).thenThrow(new NotFoundException(
                "INSPECTION_REPORT_NOT_AVAILABLE", "not available"));

        given()
                .when()
                .get("/inspections/%s/report".formatted(inspectionId))
                .then()
                .statusCode(404)
                .body("code", equalTo("INSPECTION_REPORT_NOT_AVAILABLE"));
    }
}
