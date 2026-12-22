package ai.motoria.inspection.rest;

import ai.motoria.inspection.dto.InspectionViews;
import ai.motoria.inspection.service.ObdReportService;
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
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-obd: roles of the scanner report import, the printed OBD report and the original file. */
@QuarkusTest
class ObdReportResourceTest {

    @InjectMock
    ObdReportService obdReportService;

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
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void onlyThePartnerImportsTheReport() {
        given().contentType("application/json").body("{\"text\":\"P0301\"}")
                .when().post("/inspections/" + UUID.randomUUID() + "/obd-report/preview")
                .then().statusCode(403);
        verify(obdReportService, never()).preview(any(), any());
    }

    @Test
    @TestSecurity(user = "partner-1", roles = "PARTNER")
    void partnerGetsThePreview() {
        UUID id = UUID.randomUUID();
        when(obdReportService.preview(eq(id), any())).thenReturn(new InspectionViews.ObdPreview(null, "text/plain", 5,
                null, null, null, null, java.util.List.of(), true, null, null, null, null, null, null, false, null));

        given().contentType("application/json").body("{\"text\":\"sin codigos\"}")
                .when().post("/inspections/" + id + "/obd-report/preview")
                .then().statusCode(200).body("noCodes", equalTo(true));
    }

    @Test
    @TestSecurity(user = "partner-1", roles = "PARTNER")
    void confirmNeedsTheCodeList() {
        given().contentType("application/json").body("{\"report\":{\"text\":\"P0301\"}}")
                .when().post("/inspections/" + UUID.randomUUID() + "/obd-report")
                .then().statusCode(400);
    }

    @Test
    void printedReportIsAPdf() {
        UUID id = UUID.randomUUID();
        when(obdReportService.pdf(eq(id), eq("es"))).thenReturn("%PDF-1.7".getBytes());

        given().when().get("/inspections/" + id + "/obd-report.pdf")
                .then().statusCode(200).contentType("application/pdf");
    }

    @Test
    @TestSecurity(user = "partner-1", roles = "PARTNER")
    void originalFileOnlyForTheBackoffice() {
        given().when().get("/backoffice/inspections/" + UUID.randomUUID() + "/obd-report/file").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeGetsTheOriginalFile() {
        UUID id = UUID.randomUUID();
        when(obdReportService.reportFile(id)).thenReturn(new InspectionViews.ObdReportFile("https://files.test/x",
                Instant.now(), "reporte.pdf", "application/pdf"));

        given().when().get("/backoffice/inspections/" + id + "/obd-report/file")
                .then().statusCode(200).body("fileName", equalTo("reporte.pdf"));
    }
}
