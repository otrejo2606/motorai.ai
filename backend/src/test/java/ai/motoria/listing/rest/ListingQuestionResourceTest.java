package ai.motoria.listing.rest;

import ai.motoria.common.dto.PageResponse;
import ai.motoria.listing.dto.ListingQuestionViews;
import ai.motoria.listing.service.ListingQuestionService;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Public questions of a listing: who may read, ask, answer and review. */
@QuarkusTest
class ListingQuestionResourceTest {

    @InjectMock
    ListingQuestionService service;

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
    }

    private static ListingQuestionViews.Question question() {
        return new ListingQuestionViews.Question(UUID.randomUUID(), "¿Tiene RTV?", Instant.now(), null, null,
                "PUBLISHED", List.of(), false, List.of(), true, false, false);
    }

    @Test
    void anyoneReadsButAskingNeedsASession() {
        UUID listing = UUID.randomUUID();
        when(service.list(eq(listing), anyInt(), anyInt()))
                .thenReturn(new ListingQuestionViews.Page(List.of(), 0, 20, 0, 10));
        given().when().get("/listings/" + listing + "/questions").then().statusCode(200)
                .body("dailyLimit", equalTo(10));
        given().contentType("application/json").body("{\"text\":\"¿Tiene RTV?\"}")
                .when().post("/listings/" + listing + "/questions").then().statusCode(401);
        verify(service, never()).ask(any(), anyString());
    }

    @Test
    @TestSecurity(user = "buyer", roles = "BUYER")
    void aSignedInPersonAsksAndReports() {
        UUID listing = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        when(service.ask(eq(listing), anyString())).thenReturn(question());
        given().contentType("application/json").body("{\"text\":\"¿Tiene RTV?\"}")
                .when().post("/listings/" + listing + "/questions").then().statusCode(200)
                .body("status", equalTo("PUBLISHED"));
        given().contentType("application/json").body("{\"text\":\"\"}")
                .when().post("/listings/" + listing + "/questions").then().statusCode(400);
        given().contentType("application/json").body("{\"text\":\"" + "a".repeat(501) + "\"}")
                .when().post("/listings/" + listing + "/questions").then().statusCode(400);
        given().when().post("/listings/" + listing + "/questions/" + questionId + "/report").then().statusCode(204);
        given().contentType("application/json").body("{\"reason\":\"Ofensiva\"}")
                .when().post("/listings/" + listing + "/questions/" + questionId + "/report").then().statusCode(204);
        verify(service).report(listing, questionId, null);
        verify(service).report(listing, questionId, "Ofensiva");
        given().when().get("/backoffice/listing-questions").then().statusCode(403);
    }

    @Test
    @TestSecurity(user = "analyst", roles = "BACKOFFICE")
    void theBackofficeReviewsTheQueue() {
        UUID questionId = UUID.randomUUID();
        when(service.toReview(anyInt(), anyInt())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0));
        given().when().get("/backoffice/listing-questions").then().statusCode(200);
        given().when().post("/backoffice/listing-questions/" + questionId + "/approve").then().statusCode(204);
        given().when().post("/backoffice/listing-questions/" + questionId + "/remove?answerOnly=true").then()
                .statusCode(204);
        verify(service).approve(questionId);
        verify(service).remove(questionId, true);
    }
}
