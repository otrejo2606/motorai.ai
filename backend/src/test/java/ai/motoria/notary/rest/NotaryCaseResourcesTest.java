package ai.motoria.notary.rest;

import ai.motoria.notary.service.BackofficeCaseService;
import ai.motoria.notary.service.DeedTemplateService;
import ai.motoria.notary.service.NotaryCaseService;
import ai.motoria.notary.service.PartyCaseService;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Roles and validation of the notarial file (add-modulo-notarios D10): /notary/cases only for NOTARY, the backoffice
 * routes only for BACKOFFICE or ADMIN, the parties' routes for any authenticated user (the service answers 404 to
 * whoever is not a party) and the code format checked before the service.
 */
@QuarkusTest
class NotaryCaseResourcesTest {

    private static final String CASE = "/notary/cases/" + UUID.randomUUID();

    @InjectMock
    NotaryCaseService notaryCaseService;

    @InjectMock
    PartyCaseService partyCaseService;

    @InjectMock
    BackofficeCaseService backofficeCaseService;

    @InjectMock
    DeedTemplateService deedTemplateService;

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
    void theFileNeedsAuthentication() {
        given().when().get("/notary/cases").then().statusCode(401);
        given().when().get("/transfers/" + UUID.randomUUID() + "/case").then().statusCode(401);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void aBuyerCannotUseTheNotaryRoutes() {
        given().when().get("/notary/cases").then().statusCode(403);
        given().when().get(CASE).then().statusCode(403);
        given().contentType("application/json").body("{\"body\":\"x\"}").when().post(CASE + "/drafts")
                .then().statusCode(403);
        given().when().get("/notary/deed-templates").then().statusCode(403);
        verify(notaryCaseService, never()).list(null, false);
    }

    @Test
    @TestSecurity(user = "notary-1", roles = "NOTARY")
    void aNotaryCannotUseTheBackofficeRoutes() {
        given().when().get("/backoffice/notary-cases/" + UUID.randomUUID()).then().statusCode(403);
        given().when().get("/backoffice/deed-templates").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "notary-1", roles = "NOTARY")
    void theNotaryListsTheirFiles() {
        when(notaryCaseService.list(null, false)).thenReturn(List.of());

        given().when().get("/notary/cases").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void theCodeMustHaveSixDigits() {
        given().contentType("application/json").body("{\"code\":\"12ab56\"}")
                .when().post("/transfers/" + UUID.randomUUID() + "/case/accept")
                .then().statusCode(400).body("code", equalTo("VALIDATION_ERROR"));
        given().contentType("application/json").body("{\"channel\":\"PIGEON\"}")
                .when().post("/transfers/" + UUID.randomUUID() + "/case/code")
                .then().statusCode(400);
    }
}
