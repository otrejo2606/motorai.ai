package ai.motoria.inspection.rest;

import ai.motoria.inspection.dto.TiveViews;
import ai.motoria.inspection.service.TiveCardService;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.keys.KeyCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** add-lectura-tive-dekra: roles of the TIVE card endpoints. */
@QuarkusTest
class TiveCardResourceTest {

    @InjectMock
    TiveCardService tiveCardService;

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
    void thePublicReadsTheVerifiedCard() {
        UUID id = UUID.randomUUID();
        when(tiveCardService.forListing(id)).thenReturn(TiveViews.ListingTive.NONE);

        given().when().get("/listings/" + id + "/tive").then().statusCode(200).body("verified", nullValue());
    }

    @Test
    @TestSecurity(user = "partner-1", roles = "PARTNER")
    void theWorkshopDoesNotUpload() {
        given().contentType("application/json").body("{\"card\":{\"contentBase64\":\"eA==\"}}")
                .when().post("/listings/" + UUID.randomUUID() + "/tive")
                .then().statusCode(403);
        verify(tiveCardService, never()).submit(any(), any());
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void theSellerUploads() {
        UUID id = UUID.randomUUID();
        given().contentType("application/json").body("{\"fileName\":\"tive.png\",\"contentBase64\":\"eA==\"}")
                .when().post("/listings/" + id + "/tive/preview")
                .then().statusCode(204);
        verify(tiveCardService).preview(eq(id), any());
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void uploadNeedsTheFile() {
        given().contentType("application/json").body("{\"fileName\":\"tive.png\"}")
                .when().post("/listings/" + UUID.randomUUID() + "/tive/preview")
                .then().statusCode(400);
    }

    @Test
    @TestSecurity(user = "partner-1", roles = "PARTNER")
    void theWorkshopSeesTheCardOfTheInspection() {
        UUID id = UUID.randomUUID();
        when(tiveCardService.forInspection(id)).thenReturn(TiveViews.ListingTive.NONE);

        given().when().get("/inspections/" + id + "/tive").then().statusCode(200);
    }

    @Test
    @TestSecurity(user = "seller-1", roles = "SELLER")
    void onlyTheBackofficeReviews() {
        given().when().get("/backoffice/tive-cards").then().statusCode(403);
        given().contentType("application/json").body("{\"note\":\"x\"}")
                .when().post("/backoffice/tive-cards/" + UUID.randomUUID() + "/reject").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst-1", roles = "BACKOFFICE")
    void rejectNeedsANote() {
        given().contentType("application/json").body("{\"note\":\"\"}")
                .when().post("/backoffice/tive-cards/" + UUID.randomUUID() + "/reject").then().statusCode(400);
    }
}
