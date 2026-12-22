package ai.motoria.common.security;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

@QuarkusTest
class RequestBodyLimitsHttpTest {

    @Test
    void webhookBodyLargerThan64KbAnswers413() {
        given().contentType("application/json").body(new byte[70 * 1024])
                .when().post("/whatsapp/webhook")
                .then().statusCode(413).body("code", equalTo("MEDIA_TOO_LARGE"));
    }

    @Test
    void ordinaryRouteLargerThan2MbAnswers413() {
        given().contentType("application/json").body(new byte[2 * 1024 * 1024 + 10])
                .when().post("/listings")
                .then().statusCode(413);
    }
}
