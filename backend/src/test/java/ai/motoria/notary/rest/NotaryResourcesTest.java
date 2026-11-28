package ai.motoria.notary.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.notary.service.NotaryApplicationService;
import ai.motoria.notary.service.NotaryReviewService;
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

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Roles on /notary/application (any authenticated user) and /admin/notaries (ADMIN only), add-inscripcion-notarios.
 */
@QuarkusTest
class NotaryResourcesTest {

    @InjectMock
    NotaryApplicationService notaryApplicationService;

    @InjectMock
    NotaryReviewService notaryReviewService;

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
    void applicationRequiresAuthentication() {
        given()
                .when()
                .get("/notary/application")
                .then()
                .statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void invalidEmailIsRejectedBeforeTheService() {
        given()
                .contentType("application/json")
                .body("""
                        {"professionalEmail": "no-es-un-correo"}
                        """)
                .when()
                .put("/notary/application")
                .then()
                .statusCode(400)
                .body("code", equalTo("VALIDATION_ERROR"));
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void invalidOfficeHoursAreRejectedBeforeTheService() {
        given()
                .contentType("application/json")
                .body("""
                        {"officeHours": [{"day": "MONDAY", "opensAt": "25:00", "closesAt": "17:00"}]}
                        """)
                .when()
                .put("/notary/application")
                .then()
                .statusCode(400);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void sellerCannotOpenTheNotaryQueue() {
        given()
                .when()
                .get("/admin/notaries")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void backofficeAnalystCannotOpenTheNotaryQueue() {
        given()
                .when()
                .get("/admin/notaries")
                .then()
                .statusCode(403);
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void adminListsTheQueue() {
        when(notaryReviewService.list(any(), any(), anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given()
                .when()
                .get("/admin/notaries?status=PENDING&alert=EXPIRING_SOON")
                .then()
                .statusCode(200)
                .body("total", equalTo(0));
    }

    @Test
    @TestSecurity(user = "admin-1", roles = "ADMIN")
    void rejectionWithoutReasonIsRejected() {
        given()
                .contentType("application/json")
                .body("""
                        {"reason": ""}
                        """)
                .when()
                .post("/admin/notaries/00000000-0000-0000-0000-000000000001/reject")
                .then()
                .statusCode(400);
    }
}
