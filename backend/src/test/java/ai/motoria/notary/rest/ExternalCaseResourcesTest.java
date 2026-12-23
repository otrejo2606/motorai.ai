package ai.motoria.notary.rest;

import ai.motoria.notary.domain.TransferOrigin;
import ai.motoria.notary.domain.TransferParty;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalCaseCreated;
import ai.motoria.notary.dto.NotaryCaseDtos.ExternalCaseRequest;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteAccepted;
import ai.motoria.notary.dto.NotaryCaseDtos.InviteLink;
import ai.motoria.notary.dto.NotaryCaseDtos.InvitePreview;
import ai.motoria.notary.service.ExternalCaseService;
import ai.motoria.notary.service.TransferBackofficeService;
import ai.motoria.common.dto.PageResponse;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Roles and validation of the external notarial file (add-tramite-notarial-externo): only a NOTARY opens one, the
 * invitation routes take any authenticated account (the service decides), the token never travels in the address and
 * the backoffice tray filters by origin.
 */
@QuarkusTest
class ExternalCaseResourcesTest {

    private static final String TOKEN = "un-token-de-prueba-0123456789-abcdefghij";
    private static final String PARTY = "{\"fullName\":\"%s\",\"idType\":\"NATIONAL_ID\",\"idNumber\":\"%s\","
            + "\"email\":\"%s\",\"phone\":\"+506 8888-1111\"}";

    @InjectMock
    ExternalCaseService externalCaseService;

    @InjectMock
    TransferBackofficeService backofficeService;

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

    private static String body(String plate, String sellerEmail, String authorized) {
        return "{\"plate\":\"" + plate + "\",\"brand\":\"Toyota\",\"model\":\"Corolla\",\"year\":2018,"
                + "\"declaredPrice\":9800000,\"currency\":\"CRC\",\"costPayer\":\"BUYER\","
                + "\"seller\":" + PARTY.formatted("Persona Vendedora", "1-0234-0567", sellerEmail) + ","
                + "\"buyer\":" + PARTY.formatted("Persona Compradora", "203450678", "compra@ejemplo.test") + ","
                + "\"partiesAuthorized\":" + authorized + "}";
    }

    @Test
    void everythingNeedsAuthentication() {
        given().contentType("application/json").body(body("DEM471", "vende@ejemplo.test", "true"))
                .when().post("/notary/cases/external").then().statusCode(401);
        given().contentType("application/json").body("{\"token\":\"" + TOKEN + "\"}")
                .when().post("/transfer-invites/preview").then().statusCode(401);
        given().contentType("application/json")
                .body("{\"token\":\"" + TOKEN + "\",\"consent\":true,\"consentVersion\":\"2026-12\"}")
                .when().post("/transfer-invites/accept").then().statusCode(401);
        verify(externalCaseService, never()).open(any());
    }

    @Test
    @TestSecurity(user = "buyer-1", roles = "BUYER")
    void onlyANotaryOpensResendsOrCancelsAnExternalFile() {
        String file = "/notary/cases/" + UUID.randomUUID();
        given().contentType("application/json").body(body("DEM471", "vende@ejemplo.test", "true"))
                .when().post("/notary/cases/external").then().statusCode(403);
        given().contentType("application/json").body("{}").when().post(file + "/invites/SELLER/resend")
                .then().statusCode(403);
        given().contentType("application/json").body("{\"reason\":\"x\"}").when().post(file + "/cancel")
                .then().statusCode(403);
        verify(externalCaseService, never()).open(any());
        verify(externalCaseService, never()).cancel(any(), anyString());
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theBackofficeDoesNotOpenFilesOnBehalfOfANotary() {
        given().contentType("application/json").body(body("DEM471", "vende@ejemplo.test", "true"))
                .when().post("/notary/cases/external").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "notary-1", roles = "NOTARY")
    void aNotaryOpensAnExternalFile() {
        UUID id = UUID.randomUUID();
        when(externalCaseService.open(any())).thenReturn(new ExternalCaseCreated(id, "TR-2026-0200", List.of(
                new InviteLink("SELLER", "http://localhost:5173/transfers/invite#" + TOKEN, Instant.now(), true))));

        given().contentType("application/json").body(body("dem-471", "vende@ejemplo.test", "true"))
                .when().post("/notary/cases/external")
                .then().statusCode(200).body("caseNumber", equalTo("TR-2026-0200")).body("invites", hasSize(1));

        ArgumentCaptor<ExternalCaseRequest> request = ArgumentCaptor.forClass(ExternalCaseRequest.class);
        verify(externalCaseService).open(request.capture());
        assertEquals("dem-471", request.getValue().plate());
        assertEquals("1-0234-0567", request.getValue().seller().idNumber());
        assertEquals(Boolean.TRUE, request.getValue().partiesAuthorized());
    }

    @Test
    @TestSecurity(user = "notary-1", roles = "NOTARY")
    void theFormIsValidatedBeforeTheService() {
        given().contentType("application/json").body(body("DEM471", "no-es-un-correo", "true"))
                .when().post("/notary/cases/external")
                .then().statusCode(400).body("code", equalTo("VALIDATION_ERROR"));
        given().contentType("application/json").body(body("", "vende@ejemplo.test", "true"))
                .when().post("/notary/cases/external").then().statusCode(400);
        given().contentType("application/json").body(body("DEM471", "vende@ejemplo.test", "null"))
                .when().post("/notary/cases/external").then().statusCode(400);
        given().contentType("application/json")
                .body(body("DEM471", "vende@ejemplo.test", "true").replace("\"year\":2018", "\"year\":1800"))
                .when().post("/notary/cases/external").then().statusCode(400);
        given().contentType("application/json")
                .body(body("DEM471", "vende@ejemplo.test", "true").replace("9800000", "-1"))
                .when().post("/notary/cases/external").then().statusCode(400);
        given().contentType("application/json")
                .body(body("DEM471", "vende@ejemplo.test", "true").replace("\"buyer\":", "\"other\":"))
                .when().post("/notary/cases/external").then().statusCode(400);
        given().contentType("application/json").body("{\"reason\":\" \"}")
                .when().post("/notary/cases/" + UUID.randomUUID() + "/cancel").then().statusCode(400);
        given().contentType("application/json").body("{}")
                .when().post("/notary/cases/" + UUID.randomUUID() + "/invites/NOTARY/resend").then().statusCode(404);
        verify(externalCaseService, never()).open(any());
        verify(externalCaseService, never()).cancel(any(), anyString());
        verify(externalCaseService, never()).resendInvite(any(), any(), any());
    }

    @Test
    @TestSecurity(user = "notary-1", roles = "NOTARY")
    void theNotaryResendsAnInvitationAndCancelsTheirFile() {
        UUID id = UUID.randomUUID();

        given().contentType("application/json").body("{\"email\":\"nuevo@ejemplo.test\"}")
                .when().post("/notary/cases/" + id + "/invites/BUYER/resend").then().statusCode(204);
        given().contentType("application/json").body("{\"reason\":\"Las partes desistieron\"}")
                .when().post("/notary/cases/" + id + "/cancel").then().statusCode(204);

        verify(externalCaseService).resendInvite(eq(id), eq(TransferParty.BUYER), any());
        verify(externalCaseService).cancel(id, "Las partes desistieron");
    }

    @Test
    @TestSecurity(user = "person-1", roles = "BUYER")
    void anyAccountPresentsAnInvitationWithTheTokenInTheBody() {
        UUID transferId = UUID.randomUUID();
        when(externalCaseService.preview(TOKEN)).thenReturn(new InvitePreview("OPEN", null, "TR-2026-0200", "BUYER",
                "Persona Compradora", "•••••0678", "Lic. Notaria", "Notaría de ejemplo", "DEM471", "Toyota", "Corolla",
                2018, "2026-12", Instant.now()));
        when(externalCaseService.accept(any())).thenReturn(new InviteAccepted(transferId, "BUYER"));

        given().contentType("application/json").body("{\"token\":\"" + TOKEN + "\"}")
                .when().post("/transfer-invites/preview")
                .then().statusCode(200).body("state", equalTo("OPEN")).body("plate", equalTo("DEM471"));
        given().contentType("application/json")
                .body("{\"token\":\"" + TOKEN + "\",\"consent\":true,\"consentVersion\":\"2026-12\"}")
                .when().post("/transfer-invites/accept")
                .then().statusCode(200).body("transferId", equalTo(transferId.toString()));
    }

    @Test
    @TestSecurity(user = "person-1", roles = "BUYER")
    void aMalformedTokenOrAMissingConsentIsRefusedBeforeTheService() {
        given().contentType("application/json").body("{\"token\":\"corto\"}")
                .when().post("/transfer-invites/preview").then().statusCode(400);
        given().contentType("application/json").body("{\"token\":\"con espacios y simbolos !!! 0123456789\"}")
                .when().post("/transfer-invites/preview").then().statusCode(400);
        given().contentType("application/json").body("{\"token\":\"" + TOKEN + "\"}")
                .when().post("/transfer-invites/accept").then().statusCode(400);
        given().when().get("/transfer-invites/" + TOKEN).then().statusCode(404);
        verify(externalCaseService, never()).preview(anyString());
        verify(externalCaseService, never()).accept(any());
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void theBackofficeTrayFiltersByOrigin() {
        when(backofficeService.list(any(), any(), eq(0), eq(20))).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));

        given().when().get("/backoffice/transfers?origin=EXTERNAL").then().statusCode(200);
        given().when().get("/backoffice/transfers").then().statusCode(200);
        given().when().get("/backoffice/transfers?origin=OTHER").then().statusCode(404);

        verify(backofficeService).list(isNull(), eq(TransferOrigin.EXTERNAL), eq(0), eq(20));
        verify(backofficeService).list(isNull(), isNull(), eq(0), eq(20));
    }
}
